package fr.an.spark.gateway.clusters.k8s;

import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClusterApp;
import fr.an.spark.gateway.clusters.SparkClusterAppKey;
import fr.an.spark.gateway.clusters.SparkEventFileSummary;
import fr.an.spark.gateway.clusters.k8s.crd.SparkApplication;
import fr.an.spark.gateway.clusters.k8s.crd.SparkApplicationStatus;
import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteDir;
import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteFile;
import fr.an.spark.gateway.dto.eventSummary.SparkAppSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.TopEventSummariesRetainPolicy;
import fr.an.spark.gateway.eventSummary.SparkAppSummaryBuilder;
import fr.an.spark.gateway.eventlog.model.SparkEvent;
import fr.an.spark.gateway.utils.JsonUtils;
import fr.an.spark.gateway.utils.LsUtils;
import fr.an.spark.gateway.utils.MapUtils;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Queue;

/**
 * {@link SparkClusterApp} implementation for a Spark app running on Kubernetes. Two independent
 * sources feed this object's state:
 * <ul>
 *   <li>the k8s {@code SparkApplication} custom resource (via {@code K8sSparkCluster}'s Informer),
 *       giving near-realtime {@link #applicationId}, {@link #state}, {@link #executorPodStates};</li>
 *   <li>the Spark event logs themselves, read lazily through {@link AbstractRemoteDir} /
 *       {@link AbstractRemoteFile} (event-log dir may only appear/be complete once the app finishes).</li>
 * </ul>
 */
@Slf4j
public class K8sSparkClusterApp extends SparkClusterApp {

    private static final String SPARK_APP_SUMMARY_SUFFIX = "-sparkapp-summary.json";
    private static final String SPARK_EVENT_SUMMARIES_SUFFIX = "-sparkevent-summaries.json";

    private volatile AbstractRemoteDir appDir;

    /**
     * name of the k8s namespace/resource this app's SparkApplication CRD lives in, if discovered
     * via the Informer. Null if this app was only discovered by scanning the event-log dir.
     */
    private volatile String k8sNamespace;

    /** latest SparkApplication CRD, as synced by {@code K8sSparkCluster}'s Informer. */
    private volatile SparkApplication sparkApplicationResource;

    /** dynamic allocation settings, parsed once from spec.sparkConf/spec.dynamicAllocation on first sync. */
    private volatile K8sSparkDynamicAllocationInfo dynamicAllocationInfo;

    /** driver/executor cpu+memory requests, parsed once from spec.sparkConf on first sync. */
    private volatile K8sSparkResourceRequestsInfo resourceRequestsInfo;

    private static final int MAX_RETAINED_POD_EVENTS = 200;

    /** podName -> latest Pod snapshot (phase/conditions/containerStatuses/requests+limits/nodeName), from the Pods Informer. */
    private final Map<String, K8sPodInfo> podInfos = new LinkedHashMap<>();

    /** nodeName -> latest Node snapshot, resolved (via podInfos' nodeName) for nodes currently hosting one of this app's pods. */
    private final Map<String, K8sNodeInfo> nodeInfos = new LinkedHashMap<>();

    /** bounded, most-recent-last, list of k8s Events referencing one of this app's pods. */
    private final Deque<K8sPodEventInfo> recentPodEvents = new ArrayDeque<>();

    // -----------------------------------------------------------------------------------------------------------------

    public K8sSparkClusterApp(SparkCluster cluster, SparkClusterAppKey appKey, AbstractRemoteDir appDir) {
        super(cluster, appKey);
        this.appDir = appDir;
    }

    // -----------------------------------------------------------------------------------------------------------------

    public SparkApplication getSparkApplicationResource() {
        return sparkApplicationResource;
    }

    public K8sSparkDynamicAllocationInfo getDynamicAllocationInfo() {
        return dynamicAllocationInfo;
    }

    public K8sSparkResourceRequestsInfo getResourceRequestsInfo() {
        return resourceRequestsInfo;
    }

    public String getDriverPodName() {
        var status = (sparkApplicationResource != null) ? sparkApplicationResource.getStatus() : null;
        return (status != null && status.getDriverInfo() != null) ? status.getDriverInfo().getPodName() : null;
    }

    public String getApplicationId() {
        var status = (sparkApplicationResource != null) ? sparkApplicationResource.getStatus() : null;
        return (status != null) ? status.getSparkApplicationId() : null;
    }

    public SparkApplicationStatus.ApplicationStateType getState() {
        var status = (sparkApplicationResource != null) ? sparkApplicationResource.getStatus() : null;
        return (status != null && status.getApplicationState() != null) ? status.getApplicationState().getState() : null;
    }

    public Map<String, SparkApplicationStatus.ExecutorState> getExecutorPodStates() {
        var status = (sparkApplicationResource != null) ? sparkApplicationResource.getStatus() : null;
        return (status != null && status.getExecutorState() != null) ? status.getExecutorState() : Map.of();
    }

    public void setAppDir(AbstractRemoteDir appDir) {
        this.appDir = appDir;
    }

    public synchronized Map<String, K8sPodInfo> getPodInfos() {
        return Map.copyOf(podInfos);
    }

    public synchronized Map<String, K8sNodeInfo> getNodeInfos() {
        return Map.copyOf(nodeInfos);
    }

    public synchronized List<K8sPodEventInfo> getRecentPodEvents() {
        return List.copyOf(recentPodEvents);
    }

    /**
     * Called by {@code K8sSparkCluster}'s SparkApplication Informer whenever the CRD is added/updated,
     * to synchronize k8s-sourced state onto this app (applicationId, state, per-executor-pod state).
     * Does not touch anything derived from Spark event logs.
     */
    public synchronized void syncFromK8sResource(SparkApplication resource) {
        this.k8sNamespace = resource.getMetadata() != null ? resource.getMetadata().getNamespace() : null;
        if (this.sparkApplicationResource == null && resource.getSpec() != null) {
            // parse once, from the spec seen on first creation: sparkConf/dynamicAllocation are not
            // expected to change across CRD updates (only .status is refreshed after that).
            this.dynamicAllocationInfo = new K8sSparkDynamicAllocationInfo(resource.getSpec());
            this.resourceRequestsInfo = new K8sSparkResourceRequestsInfo(resource.getSpec());
        }
        this.sparkApplicationResource = resource;
    }

    /**
     * Called by {@code K8sSparkCluster}'s Pods Informer whenever one of this app's driver/executor
     * pods (matched via the spark-operator {@code app-name} label) is added/updated.
     */
    public synchronized void syncPod(K8sPodInfo podInfo) {
        podInfos.put(podInfo.getPodName(), podInfo);
    }

    /** Called by {@code K8sSparkCluster}'s Pods Informer when one of this app's pods is deleted. */
    public synchronized void removePod(String podName) {
        podInfos.remove(podName);
    }

    /**
     * Called by {@code K8sSparkCluster}'s Nodes Informer to keep the snapshot of nodes currently
     * hosting one of this app's pods up to date.
     */
    public synchronized void syncNode(K8sNodeInfo nodeInfo) {
        boolean hostsThisApp = podInfos.values().stream()
                .anyMatch(p -> nodeInfo.getNodeName().equals(p.getNodeName()));
        if (hostsThisApp) {
            nodeInfos.put(nodeInfo.getNodeName(), nodeInfo);
        }
    }

    /**
     * Called by {@code K8sSparkCluster}'s Events Informer whenever a k8s Event references one of
     * this app's pods. Retains only the last {@link #MAX_RETAINED_POD_EVENTS} events.
     */
    public synchronized void addPodEvent(K8sPodEventInfo podEvent) {
        recentPodEvents.addLast(podEvent);
        while (recentPodEvents.size() > MAX_RETAINED_POD_EVENTS) {
            recentPodEvents.removeFirst();
        }
    }

    private List<AbstractRemoteFile> listEventFiles() {
        List<AbstractRemoteFile> files = appDir.listFiles();
        return LsUtils.filter(files, f -> SparkEventFileSummary.matchesFileName(f.fileName));
    }

    private AbstractRemoteFile findFile(String fileName) {
        return LsUtils.findFirst(appDir.listFiles(), f -> f.fileName.equals(fileName));
    }

    @Override
    public List<SparkEventSummaryDTO> listSparkEventSummaryDTOs(int from, int limit) {
        AbstractRemoteFile eventSummariesFile = findFile(appName + SPARK_EVENT_SUMMARIES_SUFFIX);
        if (eventSummariesFile == null) {
            throw new IllegalStateException("event summaries file not found for app: " + appKey);
        }
        List<SparkEventSummaryDTO> res = new ArrayList<>(limit);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(eventSummariesFile.openInputStream()))) {
            // skip 'from' lines
            for (int i = 0; i < from; i++) {
                String line = reader.readLine();
                if (line == null) {
                    return res; // eof
                }
            }
            // read 'limit' lines
            for (int i = 0; i < limit; i++) {
                String line = reader.readLine();
                if (line == null) {
                    return res; // eof
                }
                try {
                    SparkEventSummaryDTO eventSummary = JsonUtils.parseJson(line, SparkEventSummaryDTO.class);
                    res.add(eventSummary);
                } catch (Exception ex) {
                    log.warn("Failed to parse event summary line: " + line + " .. ignore, no rethrow " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read event summaries file for " + appKey, ex);
        }
        return res;
    }

    @Override
    public SparkAppSummaryDTO buildAppSummaryDTO() {
        AbstractRemoteFile summaryFile = findFile(appName + SPARK_APP_SUMMARY_SUFFIX);
        if (summaryFile != null) {
            // load from summary file
            return readSparkAppSummaryFile(summaryFile);
        } else {
            // need parse first few events + write events summaries file...
            return readSparkEventsAndWriteEventSummaries();
        }
    }

    protected SparkAppSummaryDTO readSparkAppSummaryFile(AbstractRemoteFile summaryFile) {
        try (var reader = new BufferedReader(new InputStreamReader(summaryFile.openInputStream()))) {
            return SparkAppSummaryBuilder.readJson(reader);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read summary event log for " + appKey, ex);
        }
    }

    protected SparkAppSummaryDTO readSparkEventsAndWriteEventSummaries() {
        // NB: the shared k8s history dir is treated as read-only; computed summaries are not written back.
        var topRetainPolicy = new TopEventSummariesRetainPolicy(cluster.getTopEventSummariesRetainPolicy());
        var appSummaryBuilder = new SparkAppSummaryBuilder(clusterName, appName,
                topRetainPolicy,
                null);

        List<AbstractRemoteFile> eventFiles = listEventFiles();
        List<SparkEventFileSummary> fileSummaries = LsUtils.map(eventFiles, f -> SparkEventFileSummary.parseFileName(f.fileName));
        Map<Integer, SparkEventFileSummary> fileSummariesByNum = MapUtils.toMap(fileSummaries, fs -> fs.fileNum);

        for (int fileNum = 1; ; fileNum++) {
            SparkEventFileSummary fileSummary = fileSummariesByNum.get(fileNum);
            if (fileSummary == null) {
                // no more "events_*_spark-*" file
                break;
            }
            AbstractRemoteFile file = findFile(fileSummary.fileName);
            try (InputStream fileStream = file.openInputStream()) {
                var lineReader = fileSummary.streamToLineReader(fileStream);

                // *** The Biggy ***
                appSummaryBuilder.readSparkEvents(lineReader);

            } catch (IOException ex) {
                throw new RuntimeException("Failed to read " + fileSummary.fileName, ex);
            }
        }

        return appSummaryBuilder.build();
    }

    @Override
    public Iterator<SparkEvent> getSparkEventsIterator() {
        return new InnerSparkEventsIterator();
    }

    protected class InnerSparkEventsIterator implements Iterator<SparkEvent> {

        private final Queue<AbstractRemoteFile> pendingFiles;
        private BufferedReader currentFileReader;
        private String nextLine;

        public InnerSparkEventsIterator() {
            List<AbstractRemoteFile> sortedFiles = LsUtils.sortBy(listEventFiles(), f -> f.fileName);
            this.pendingFiles = new LinkedList<>(sortedFiles);
            this.currentFileReader = null;
            this.nextLine = null;
            advance();
        }

        private void advance() {
            try {
                while (true) {
                    if (currentFileReader == null) {
                        AbstractRemoteFile nextFile = pendingFiles.poll();
                        if (nextFile == null) {
                            nextLine = null;
                            return; // no more files
                        }
                        currentFileReader = new BufferedReader(new InputStreamReader(nextFile.openInputStream()));
                    }
                    nextLine = currentFileReader.readLine();
                    if (nextLine != null) {
                        return; // got a line
                    } else {
                        currentFileReader.close();
                        currentFileReader = null; // move to next file
                    }
                }
            } catch (IOException ex) {
                throw new RuntimeException("Failed to read spark events", ex);
            }
        }

        @Override
        public boolean hasNext() {
            return nextLine != null;
        }

        @Override
        public SparkEvent next() {
            if (nextLine == null) {
                throw new NoSuchElementException();
            }
            SparkEvent event = JsonUtils.parseJson(nextLine, SparkEvent.class);
            advance();
            return event;
        }
    }

}
