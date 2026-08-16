package fr.an.spark.gateway.clusters.k8s;

import fr.an.spark.gateway.clusters.EventLogTrackerReader;
import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClusterApp;
import fr.an.spark.gateway.clusters.SparkClusterAppKey;
import fr.an.spark.gateway.clusters.SparkEventFileSummary;
import fr.an.spark.gateway.clusters.k8s.crd.SparkApplication;
import fr.an.spark.gateway.clusters.k8s.crd.SparkApplicationStatus;
import fr.an.spark.gateway.clusters.k8s.resources.K8sNodeInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sPodEventInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sPodInfo;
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
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * {@link SparkClusterApp} implementation for a Spark app running on Kubernetes.
 * </p>
 * Two independent sources feed this object's state:
 * <ul>
 *   <li>the k8s {@code SparkApplication} custom resource (via {@code K8sSparkCluster}'s Informer),
 *       giving near-realtime {@link #applicationId}, {@link #state}, {@link #executorPodStates};</li>
 *   <li>the Spark event logs themselves, read lazily through {@link AbstractRemoteDir} /
 *       {@link AbstractRemoteFile} (event-log dir may only appear/be complete once the app finishes).</li>
 * </ul>
 */
@Slf4j
@Getter
public class K8sSparkClusterApp extends SparkClusterApp {

    private static final String SPARK_APP_SUMMARY_SUFFIX = "-sparkapp-summary.json";
    private static final String SPARK_EVENT_SUMMARIES_SUFFIX = "-sparkevent-summaries.json";

    private static final int MAX_RETAINED_POD_EVENTS = 200;

    /** k8s application states after which no further event-log data is expected. */
    private static final Set<SparkApplicationStatus.ApplicationStateType> TERMINAL_STATES = Set.of(
            SparkApplicationStatus.ApplicationStateType.COMPLETED,
            SparkApplicationStatus.ApplicationStateType.FAILED,
            SparkApplicationStatus.ApplicationStateType.SUBMISSION_FAILED);

    private AbstractRemoteDir appDir;

    /** writable, day-partitioned dir for persisted summary JSON files, scoped to this cluster. Null if persistence is disabled. */
    private final AbstractRemoteDir summaryOutputDir;

    /**
     * name of the k8s namespace/resource this app's SparkApplication CRD lives in, if discovered
     * via the Informer. Null if this app was only discovered by scanning the event-log dir.
     */
    private String k8sNamespace;

    /** latest SparkApplication CRD, as synced by {@code K8sSparkCluster}'s Informer. */
    private SparkApplication sparkApplicationResource;

    /** dynamic allocation settings, parsed once from spec.sparkConf/spec.dynamicAllocation on first sync. */
    private K8sSparkDynamicAllocationInfo dynamicAllocationInfo;

    /** driver/executor cpu+memory requests, parsed once from spec.sparkConf on first sync. */
    private K8sSparkResourceRequestsInfo resourceRequestsInfo;


    /** podName -> latest Pod snapshot (phase/conditions/containerStatuses/requests+limits/nodeName), from the Pods Informer. */
    private final Map<String, K8sPodInfo> podInfos = new LinkedHashMap<>();

    /** nodeName -> latest Node snapshot, resolved (via podInfos' nodeName) for nodes currently hosting one of this app's pods. */
    private final Map<String, K8sNodeInfo> nodeInfos = new LinkedHashMap<>();

    /** bounded, most-recent-last, list of k8s Events referencing one of this app's pods. */
    private final Deque<K8sPodEventInfo> recentPodEvents = new ArrayDeque<>();

    private volatile ScheduledFuture<?> pollScheduledFuture;
    private SparkAppSummaryBuilder pollingSummaryBuilder; // kept alive across polls once started
    private long appSummaryMinSaveIntervalMillis;
    private volatile boolean summaryDirty; // true if cachedAppSummary has changes not yet persisted

    // -----------------------------------------------------------------------------------------------------------------

    public K8sSparkClusterApp(SparkCluster cluster, SparkClusterAppKey appKey, AbstractRemoteDir appDir, AbstractRemoteDir summaryOutputDir) {
        super(cluster, appKey);
        this.appDir = appDir;
        this.summaryOutputDir = summaryOutputDir;
    }

    // -----------------------------------------------------------------------------------------------------------------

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

    /** true once k8s reports a state after which no further event-log data is expected (COMPLETED/FAILED/SUBMISSION_FAILED). */
    public boolean isTerminalState() {
        return TERMINAL_STATES.contains(getState());
    }

    /**
     * Best-known day the app started on: prefers the Spark event log's own ApplicationStart
     * timestamp (only available once event logs have been parsed), falling back to the k8s
     * CRD's creationTimestamp (available immediately, even before any event file exists).
     */
    private LocalDate resolveStartDay(SparkAppSummaryDTO builtSummary) {
        if (builtSummary != null && builtSummary.applicationStart != null) {
            return Instant.ofEpochMilli(builtSummary.applicationStart.event.time).atZone(ZoneId.systemDefault()).toLocalDate();
        }
        return resolveStartDayFromK8s();
    }

    private LocalDate resolveStartDayFromK8s() {
        var metadata = (sparkApplicationResource != null) ? sparkApplicationResource.getMetadata() : null;
        String creationTimestamp = (metadata != null) ? metadata.getCreationTimestamp() : null;
        if (creationTimestamp == null) {
            return null;
        }
        return Instant.parse(creationTimestamp).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    public Map<String, SparkApplicationStatus.ExecutorState> getExecutorPodStates() {
        var status = (sparkApplicationResource != null) ? sparkApplicationResource.getStatus() : null;
        return (status != null && status.getExecutorState() != null) ? status.getExecutorState() : Map.of();
    }

    public void setAppDir(AbstractRemoteDir appDir) {
        this.appDir = appDir;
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
        SparkAppSummaryDTO persisted = readPersistedSummaryIfAny();
        if (persisted != null) {
            return persisted;
        }
        AbstractRemoteFile summaryFile = findFile(appName + SPARK_APP_SUMMARY_SUFFIX);
        if (summaryFile != null) {
            // load from summary file
            return readSparkAppSummaryFile(summaryFile);
        } else {
            return buildSummaryFromEventLogs();
        }
    }

    /**
     * Overridden so an in-progress (not-yet-terminal) app's summary is never cached forever
     * by the base class - it must reflect live progress on every call until this app is
     * known to be finished (persisted, or a terminal k8s state was observed).
     */
    @Override
    public SparkAppSummaryDTO toAppSummaryDTO() {
        if (cachedAppSummary != null) {
            return cachedAppSummary;
        }
        SparkAppSummaryDTO res = buildAppSummaryDTO();
        if (isTerminalState() || res.applicationEnd != null) {
            cachedAppSummary = res;
        }
        return res;
    }

    /** Reads the persisted summary file for this app's resolved day, if one already exists. */
    private SparkAppSummaryDTO readPersistedSummaryIfAny() {
        if (summaryOutputDir == null) {
            return null;
        }
        String sparkApplicationId = getApplicationId();
        if (sparkApplicationId == null) {
            return null;
        }
        LocalDate day = resolveStartDayFromK8s();
        if (day == null) {
            return null;
        }
        return K8sSparkAppSummaryStore.read(summaryOutputDir, day, sparkApplicationId);
    }

    /**
     * Called periodically by {@code K8sSparkCluster}'s sweep. If this app has reached a
     * terminal k8s state and isn't already persisted, builds its summary from the event logs
     * and writes it to the day-partitioned summary store. No-op while the app is still running.
     */
    public void persistSummaryIfFinishedAndNotYetPersisted() {
        if (summaryOutputDir == null || !isTerminalState()) {
            return;
        }
        String sparkApplicationId = getApplicationId();
        if (sparkApplicationId == null) {
            return;
        }
        LocalDate probeDay = resolveStartDayFromK8s();
        if (probeDay != null && K8sSparkAppSummaryStore.exists(summaryOutputDir, probeDay, sparkApplicationId)) {
            return; // already persisted
        }

        SparkAppSummaryDTO summary = buildSummaryFromEventLogs();
        LocalDate day = resolveStartDay(summary);
        if (day == null) {
            log.warn("Cannot resolve start day for app {} ({}), skipping persistence", appName, sparkApplicationId);
            return;
        }
        K8sSparkAppSummaryStore.write(summaryOutputDir, day, sparkApplicationId, summary);
        cachedAppSummary = summary;
    }

    protected SparkAppSummaryDTO readSparkAppSummaryFile(AbstractRemoteFile summaryFile) {
        try (var reader = new BufferedReader(new InputStreamReader(summaryFile.openInputStream()))) {
            return SparkAppSummaryBuilder.readJson(reader);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read summary event log for " + appKey, ex);
        }
    }

    /**
     * Persists comment edits into the day-partitioned summary store, so they survive restarts
     * the same way a finished app's computed summary does. Requires this app to already be
     * resolvable to a day-partitioned location (persisted summaryOutputDir configured, known
     * k8s applicationId, and a resolvable start day) - otherwise comment edits cannot be persisted
     * yet (ex: app not yet observed via the k8s Informer).
     */
    @Override
    protected void persistAppSummary(SparkAppSummaryDTO summary) {
        if (summaryOutputDir == null) {
            throw new UnsupportedOperationException("No summaryOutputDir configured for cluster " + clusterName + ", cannot persist comments for " + appKey);
        }
        String sparkApplicationId = getApplicationId();
        if (sparkApplicationId == null) {
            throw new UnsupportedOperationException("Unknown k8s applicationId yet for " + appKey + ", cannot persist comments");
        }
        LocalDate day = resolveStartDay(summary);
        if (day == null) {
            throw new UnsupportedOperationException("Cannot resolve start day for " + appKey + ", cannot persist comments");
        }
        K8sSparkAppSummaryStore.write(summaryOutputDir, day, sparkApplicationId, summary);
    }

    protected SparkAppSummaryDTO buildSummaryFromEventLogs() {
        // NB: the shared k8s history dir is treated as read-only; this only builds the summary
        // in-memory. Persisting it (if the app is finished) is the sweep's responsibility - see
        // persistSummaryIfFinishedAndNotYetPersisted().
        var topRetainPolicy = new TopEventSummariesRetainPolicy(cluster.getTopEventSummariesRetainPolicy());
        var appSummaryBuilder = new SparkAppSummaryBuilder(clusterName, appName,
                topRetainPolicy,
                null);

        List<AbstractRemoteFile> eventFiles = listEventFiles();
        List<SparkEventFileSummary> fileSummaries = LsUtils.map(eventFiles, f -> SparkEventFileSummary.parseFileName(f.fileName));
        Map<Integer, SparkEventFileSummary> fileSummariesByNum = MapUtils.toMap(fileSummaries, fs -> fs.fileNum);

        AbstractRemoteFile lastFile = null;
        for (int fileNum = 1; ; fileNum++) {
            SparkEventFileSummary fileSummary = fileSummariesByNum.get(fileNum);
            if (fileSummary == null) {
                // no more "events_*_spark-*" file
                break;
            }
            AbstractRemoteFile file = findFile(fileSummary.fileName);
            lastFile = file;
            try (InputStream fileStream = file.openInputStream()) {
                var lineReader = fileSummary.streamToLineReader(fileStream);

                // *** The Biggy ***
                appSummaryBuilder.readSparkEvents(lineReader);

            } catch (IOException ex) {
                throw new RuntimeException("Failed to read " + fileSummary.fileName, ex);
            }
        }

        if (lastFile != null) {
            appSummaryBuilder.lastReadFileName = lastFile.fileName;
            appSummaryBuilder.lastReadFileLength = lastFile.length();
        }
        return appSummaryBuilder.build();
    }

    // -----------------------------------------------------------------------------------------------------------------
    // incremental polling of a still-running app's event log

    /**
     * Starts polling this app's event log files for newly appended lines, every {@code pollIntervalMillis},
     * on the given shared scheduler. Idempotent (a second call while already polling is a no-op). Does
     * nothing if the app is already known to be finished (terminal k8s state, or a persisted/cold-start
     * summary already shows an ApplicationEnd event).
     */
    public synchronized void startPolling(ScheduledExecutorService scheduler, long pollIntervalMillis, long minSaveIntervalMillis) {
        if (pollScheduledFuture != null) {
            return; // idempotent - already polling
        }
        this.appSummaryMinSaveIntervalMillis = minSaveIntervalMillis;

        if (isTerminalState()) {
            log.debug("App {} already in terminal k8s state {} - not scheduling polling", appKey, getState());
            return;
        }
        SparkAppSummaryDTO existing = toAppSummaryDTO(); // triggers cold-start build if needed (existing behavior)
        if (existing.applicationEnd != null) {
            log.debug("App {} already ended - not scheduling polling", appKey);
            return;
        }
        pollScheduledFuture = scheduler.scheduleWithFixedDelay(
                this::pollNewEventsSafely, pollIntervalMillis, pollIntervalMillis, TimeUnit.MILLISECONDS);
    }

    /** Cancels any scheduled polling for this app and flushes+closes the incremental summary builder. */
    public synchronized void stopPolling() {
        if (pollScheduledFuture != null) {
            pollScheduledFuture.cancel(false);
            pollScheduledFuture = null;
        }
        if (pollingSummaryBuilder != null) {
            flushIfDirty();
            pollingSummaryBuilder.close();
            pollingSummaryBuilder = null;
        }
    }

    private void pollNewEventsSafely() {
        try {
            boolean ended = pollNewEvents();
            if (ended) {
                stopPolling();
            }
        } catch (Exception ex) {
            log.warn("App {}: unexpected error during scheduled event-log poll: {}", appKey, ex.getMessage(), ex);
        }
    }

    private synchronized boolean pollNewEvents() {
        if (pollingSummaryBuilder == null) {
            // NB: unlike LocalSparkApp, the shared k8s history dir is read-only, so there is no
            // per-app event-summaries NDJSON file to append to here (see buildSummaryFromEventLogs()'s
            // comment) - the builder is created with a null output stream, same as the cold-start path.
            var topRetainPolicy = new TopEventSummariesRetainPolicy(cluster.getTopEventSummariesRetainPolicy());
            pollingSummaryBuilder = new SparkAppSummaryBuilder(clusterName, appName, topRetainPolicy, null);

            this.eventLogTrackerReader = new EventLogTrackerReader(List.of(), pollingSummaryBuilder.getSparkContextTracker());
            List<AbstractRemoteFile> initialFiles = listEventFiles();
            String resumeFileName = cachedAppSummary != null ? cachedAppSummary.lastReadFileName : null;
            long resumeOffset = cachedAppSummary != null ? cachedAppSummary.lastReadFileLength : 0L;
            eventLogTrackerReader.seekTo(initialFiles, resumeFileName, resumeOffset);
        }

        List<AbstractRemoteFile> currentFiles = LsUtils.sortBy(listEventFiles(), f -> f.fileName);
        boolean any;
        try {
            any = eventLogTrackerReader.pollNewLines(currentFiles);
        } catch (IOException ex) {
            log.warn("App {}: failed reading new event lines: {}", appKey, ex.getMessage(), ex);
            return isTerminalState();
        }

        if (any) {
            AbstractRemoteFile currentFile = currentFiles.isEmpty() ? null : currentFiles.get(
                    Math.min(eventLogTrackerReader.getCurrentFileIndex(), currentFiles.size() - 1));
            if (currentFile != null) {
                pollingSummaryBuilder.lastReadFileName = currentFile.fileName;
                pollingSummaryBuilder.lastReadFileLength = currentFile.length();
            }
            SparkAppSummaryDTO snapshot = pollingSummaryBuilder.buildSnapshot();
            updateCachedAppSummary(snapshot);
            summaryDirty = true;
        }

        flushIfDirty();

        // stop condition: either the event log itself reports ApplicationEnd, or k8s reports a
        // terminal state (COMPLETED/FAILED/SUBMISSION_FAILED) - whichever comes first. A failed
        // submission in particular may never produce an ApplicationEnd event at all.
        return eventLogTrackerReader.hasSeenApplicationEnd() || isTerminalState();
    }

    /**
     * Persists the current cachedAppSummary if dirty, throttled by appSummaryMinSaveIntervalMillis,
     * and only once this app's k8s applicationId + start day are resolvable (persistAppSummary requires
     * both). Until then, updates stay in-memory only (cachedAppSummary), which is still visible to
     * callers via toAppSummaryDTO()/listApps().
     */
    private void flushIfDirty() {
        if (!summaryDirty || cachedAppSummary == null || summaryOutputDir == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (cachedAppSummary.lastSaveTimeMillis != 0
                && (now - cachedAppSummary.lastSaveTimeMillis) < appSummaryMinSaveIntervalMillis) {
            return;
        }
        String sparkApplicationId = getApplicationId();
        if (sparkApplicationId == null) {
            return; // not yet known - stay in-memory only for now
        }
        LocalDate day = resolveStartDay(cachedAppSummary);
        if (day == null) {
            return;
        }
        cachedAppSummary.lastSaveTimeMillis = now;
        K8sSparkAppSummaryStore.write(summaryOutputDir, day, sparkApplicationId, cachedAppSummary);
        summaryDirty = false;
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
