package fr.an.spark.gateway.clusters.k8s;

import com.azure.identity.DefaultAzureCredentialBuilder;
import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClusterApp;
import fr.an.spark.gateway.clusters.SparkClusterAppKey;
import fr.an.spark.gateway.clusters.k8s.crd.ScheduledSparkApplication;
import fr.an.spark.gateway.clusters.k8s.crd.ScheduledSparkApplicationList;
import fr.an.spark.gateway.clusters.k8s.crd.SparkApplication;
import fr.an.spark.gateway.clusters.k8s.crd.SparkApplicationList;
import fr.an.spark.gateway.clusters.k8s.executor.K8sSparkAppExecutorThreadsService;
import fr.an.spark.gateway.clusters.k8s.resources.K8sAppPodInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sNodeInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sPodEventInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sPodInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sScheduledSparkApplicationInfo;
import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteDir;
import fr.an.spark.gateway.clusters.remotedir.AdlsGen2RemoteDir;
import fr.an.spark.gateway.clusters.remotedir.HadoopRemoteDir;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties.SparkClusterConfProperties;
import fr.an.spark.gateway.dto.eventSummary.SparkAppSummaryDTO;
import fr.an.spark.gateway.dto.executor.ExecutorThreadsDumpDTO;
import io.fabric8.kubernetes.api.model.Event;
import io.fabric8.kubernetes.api.model.Node;
import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;
import io.fabric8.kubernetes.client.informers.ResourceEventHandler;
import io.fabric8.kubernetes.client.informers.SharedIndexInformer;
import jakarta.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;
import org.apache.hadoop.conf.Configuration;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * SparkCluster tracking Spark applications submitted to a Kubernetes cluster via the
 * kubeflow spark-operator {@code SparkApplication} CRD. A fabric8 {@link SharedIndexInformer}
 * watches SparkApplication resources in real time and synchronizes each corresponding
 * {@link K8sSparkClusterApp}'s k8s-sourced state (applicationId, application state, per-executor-pod
 * state). Spark event logs (read from a shared history dir, typically hdfs://, s3a://, abfss://, ...)
 * are read lazily through the generic {@link AbstractRemoteDir} abstraction (backed by
 * {@link HadoopRemoteDir} for hdfs://, s3a://, ..., or an Azure Data Lake Storage Gen2 implementation
 * for abfs://, abfss://), and only enrich the app model further once its event logs exist.
 */
@Slf4j
public class K8sSparkCluster extends SparkCluster {

    /** label set by the kubeflow spark-operator on driver/executor pods it creates, valued with the owning SparkApplication's name. */
    public static final String LABEL_SPARK_APP_NAME = "sparkoperator.k8s.io/app-name";

    protected final KubernetesClient k8sClient;

    protected final K8sSparkAppExecutorThreadsService executorThreadsService;

    @Nullable
    protected final String k8sNamespace;

    protected final AbstractRemoteDir eventLogDir;

    /** writable, day-partitioned dir for persisted per-app summary JSON files, scoped to this cluster. Null if not configured (persistence disabled). */
    @Nullable
    protected final AbstractRemoteDir summaryOutputDir;

    /** yyyy-MM-dd -> persisted app summaries for that past day, filled lazily. Today is never cached (still being written). */
    protected final Map<LocalDate, List<SparkAppSummaryDTO>> _pastDayCache = new ConcurrentHashMap<>();

    protected final SharedIndexInformer<SparkApplication> sparkApplicationInformer;
    protected final SharedIndexInformer<ScheduledSparkApplication> scheduledSparkApplicationInformer;
    protected final SharedIndexInformer<Pod> podInformer;
    protected final SharedIndexInformer<Node> nodeInformer;
    protected final SharedIndexInformer<Event> eventInformer;

    /** cluster-wide (not per-app) nodeName -> latest Node snapshot, from the Nodes Informer. */
    protected final Map<String, K8sNodeInfo> _cachedNodes = new LinkedHashMap<>();

    /** name -> latest ScheduledSparkApplication snapshot, from the ScheduledSparkApplications Informer. */
    protected final Map<String, K8sScheduledSparkApplicationInfo> _cachedScheduledSparkApplications = new LinkedHashMap<>();

    protected final Object appListLock = new Object();

    // @GuardedBy("appListLock")
    protected final Map<SparkClusterAppKey, SparkClusterApp> _cachedApps = new LinkedHashMap<>();

    protected final ScheduledExecutorService pollScheduler;
    protected final long eventLogPollIntervalMillis;
    protected final long appSummaryMinSaveIntervalMillis;

    // -----------------------------------------------------------------------------------------------------------------

    public K8sSparkCluster(SparkClusterConfProperties src,
                            ScheduledExecutorService pollScheduler,
                            long eventLogPollIntervalMillis,
                            long appSummaryMinSaveIntervalMillis) {
        super(src);
        this.pollScheduler = pollScheduler;
        this.eventLogPollIntervalMillis = eventLogPollIntervalMillis;
        this.appSummaryMinSaveIntervalMillis = appSummaryMinSaveIntervalMillis;
        this.k8sNamespace = src.getK8sNamespace();
        this.k8sClient = createKubernetesClient(src);
        this.executorThreadsService = new K8sSparkAppExecutorThreadsService(k8sClient);

        String eventLogDirUri = Objects.requireNonNull(src.getEventLogDirUri(),
                "eventLogDirUri is required for Spark Cluster type SparkEventLogDir_K8s: " + clusterName);
        this.eventLogDir = createEventLogDir(eventLogDirUri, src);

        String summaryOutputDirUri = src.getSummaryOutputDirUri();
        if (summaryOutputDirUri != null) {
            AbstractRemoteDir dir = createEventLogDir(summaryOutputDirUri, src).child(clusterName);
            dir.mkdirs();
            this.summaryOutputDir = dir;
        } else {
            this.summaryOutputDir = null;
            log.warn("summaryOutputDirUri not configured for cluster {}: persisted app summaries disabled", clusterName);
        }

        this.sparkApplicationInformer = createSparkApplicationInformer();
        this.scheduledSparkApplicationInformer = createScheduledSparkApplicationInformer();
        this.podInformer = createPodInformer();
        this.eventInformer = createEventInformer();
        this.nodeInformer = createNodeInformer();
    }

    protected SharedIndexInformer<SparkApplication> createSparkApplicationInformer() {
        var client = k8sClient.resources(SparkApplication.class, SparkApplicationList.class);
        var operation = (k8sNamespace != null) ? client.inNamespace(k8sNamespace) : client.inAnyNamespace();
        SharedIndexInformer<SparkApplication> informer = operation.inform(new ResourceEventHandler<SparkApplication>() {
            @Override
            public void onAdd(SparkApplication obj) {
                onSparkApplicationAddOrUpdate(obj);
            }

            @Override
            public void onUpdate(SparkApplication oldObj, SparkApplication newObj) {
                onSparkApplicationAddOrUpdate(newObj);
            }

            @Override
            public void onDelete(SparkApplication obj, boolean deletedFinalStateUnknown) {
                onSparkApplicationDelete(obj);
            }
        });
        informer.start();
        return informer;
    }

    protected void onSparkApplicationAddOrUpdate(SparkApplication resource) {
        String sparkAppName = resource.getMetadata().getName();
        var appKey = new SparkClusterAppKey(clusterName, sparkAppName);
        K8sSparkClusterApp app;
        boolean isNew;
        synchronized (appListLock) {
            boolean[] isNewHolder = { false };
            app = (K8sSparkClusterApp) _cachedApps.computeIfAbsent(appKey, k -> {
                isNewHolder[0] = true;
                return new K8sSparkClusterApp(this, appKey, eventLogDir.child(sparkAppName), summaryOutputDir);
            });
            isNew = isNewHolder[0];
            app.syncFromK8sResource(resource);
        }
        if (isNew) {
            // outside appListLock: startPolling() may trigger a cold-start full event-log read (blocking I/O)
            app.startPolling(pollScheduler, eventLogPollIntervalMillis, appSummaryMinSaveIntervalMillis);
        }
        log.debug("SparkApplication {} added/updated in cluster {}", sparkAppName, clusterName);
    }

    protected void onSparkApplicationDelete(SparkApplication resource) {
        String sparkAppName = resource.getMetadata().getName();
        // NB: keep the cached app around (its event logs may still be readable/useful after
        // the SparkApplication CR is deleted), just no k8s-sourced state will be refreshed for it.
        log.debug("SparkApplication {} deleted in cluster {}", sparkAppName, clusterName);
    }

    // ScheduledSparkApplications Informer: cluster-wide (not per-app) cron-scheduled templates
    // the spark-operator uses to periodically create SparkApplication runs.
    // -----------------------------------------------------------------------------------------------------------------

    protected SharedIndexInformer<ScheduledSparkApplication> createScheduledSparkApplicationInformer() {
        var client = k8sClient.resources(ScheduledSparkApplication.class, ScheduledSparkApplicationList.class);
        var operation = (k8sNamespace != null) ? client.inNamespace(k8sNamespace) : client.inAnyNamespace();
        SharedIndexInformer<ScheduledSparkApplication> informer = operation.inform(new ResourceEventHandler<ScheduledSparkApplication>() {
            @Override
            public void onAdd(ScheduledSparkApplication obj) {
                onScheduledSparkApplicationAddOrUpdate(obj);
            }

            @Override
            public void onUpdate(ScheduledSparkApplication oldObj, ScheduledSparkApplication newObj) {
                onScheduledSparkApplicationAddOrUpdate(newObj);
            }

            @Override
            public void onDelete(ScheduledSparkApplication obj, boolean deletedFinalStateUnknown) {
                onScheduledSparkApplicationDelete(obj);
            }
        });
        informer.start();
        return informer;
    }

    protected void onScheduledSparkApplicationAddOrUpdate(ScheduledSparkApplication resource) {
        var info = new K8sScheduledSparkApplicationInfo(resource);
        synchronized (appListLock) {
            _cachedScheduledSparkApplications.put(info.getName(), info);
        }
        log.debug("ScheduledSparkApplication {} added/updated in cluster {}", info.getName(), clusterName);
    }

    protected void onScheduledSparkApplicationDelete(ScheduledSparkApplication resource) {
        if (resource.getMetadata() == null) {
            return;
        }
        String name = resource.getMetadata().getName();
        synchronized (appListLock) {
            _cachedScheduledSparkApplications.remove(name);
        }
        log.debug("ScheduledSparkApplication {} deleted in cluster {}", name, clusterName);
    }

    @Override
    public List<K8sScheduledSparkApplicationInfo> listK8sScheduledSparkApplications() {
        synchronized (appListLock) {
            return new ArrayList<>(_cachedScheduledSparkApplications.values());
        }
    }

    // Pods Informer: enriches K8sSparkClusterApp with driver/executor pod phase, conditions,
    // container statuses, resource requests/limits, and assigned node.
    // -----------------------------------------------------------------------------------------------------------------

    protected SharedIndexInformer<Pod> createPodInformer() {
        var client = k8sClient.pods();
        var operation = (k8sNamespace != null) ? client.inNamespace(k8sNamespace) : client.inAnyNamespace();
        SharedIndexInformer<Pod> informer = operation.withLabel(LABEL_SPARK_APP_NAME).inform(new ResourceEventHandler<Pod>() {
            @Override
            public void onAdd(Pod obj) {
                onPodAddOrUpdate(obj);
            }

            @Override
            public void onUpdate(Pod oldObj, Pod newObj) {
                onPodAddOrUpdate(newObj);
            }

            @Override
            public void onDelete(Pod obj, boolean deletedFinalStateUnknown) {
                onPodDelete(obj);
            }
        });
        informer.start();
        return informer;
    }

    protected void onPodAddOrUpdate(Pod pod) {
        String sparkAppName = podSparkAppName(pod);
        if (sparkAppName == null) {
            return; // not a spark-operator managed pod, should not occur given the informer's label selector
        }
        var app = findCachedApp(sparkAppName);
        if (app == null) {
            return; // pod event raced ahead of the SparkApplication Informer; will be retried on next pod update
        }
        app.syncPod(new K8sPodInfo(pod));
    }

    protected void onPodDelete(Pod pod) {
        String sparkAppName = podSparkAppName(pod);
        if (sparkAppName == null || pod.getMetadata() == null) {
            return;
        }
        var app = findCachedApp(sparkAppName);
        if (app != null) {
            app.removePod(pod.getMetadata().getName());
        }
    }

    private static String podSparkAppName(Pod pod) {
        return pod.getMetadata() != null && pod.getMetadata().getLabels() != null
                ? pod.getMetadata().getLabels().get(LABEL_SPARK_APP_NAME)
                : null;
    }

    private K8sSparkClusterApp findCachedApp(String sparkAppName) {
        synchronized (appListLock) {
            for (var app : _cachedApps.values()) {
                if (app.appName.equals(sparkAppName)) {
                    return (K8sSparkClusterApp) app;
                }
            }
            return null;
        }
    }

    // Events Informer: enriches K8sSparkClusterApp with recent k8s Events (ex: FailedScheduling,
    // OOMKilled, ImagePullBackOff, ...) referencing one of its driver/executor pods.
    // -----------------------------------------------------------------------------------------------------------------

    protected SharedIndexInformer<Event> createEventInformer() {
        var client = k8sClient.v1().events();
        var operation = (k8sNamespace != null) ? client.inNamespace(k8sNamespace) : client.inAnyNamespace();
        SharedIndexInformer<Event> informer = operation.inform(new ResourceEventHandler<Event>() {
            @Override
            public void onAdd(Event obj) {
                onEventAddOrUpdate(obj);
            }

            @Override
            public void onUpdate(Event oldObj, Event newObj) {
                onEventAddOrUpdate(newObj);
            }

            @Override
            public void onDelete(Event obj, boolean deletedFinalStateUnknown) {
                // no-op: events are transient, retained events are pruned by count on K8sSparkClusterApp
            }
        });
        informer.start();
        return informer;
    }

    protected void onEventAddOrUpdate(Event event) {
        var involvedObject = event.getInvolvedObject();
        if (involvedObject == null || !"Pod".equals(involvedObject.getKind())) {
            return;
        }
        String podName = involvedObject.getName();
        // NB: the Events Informer is not label-selected (Events don't carry the source Pod's labels),
        // so resolve the owning app by matching the involved pod name against each cached app's known pods.
        K8sSparkClusterApp app = findCachedAppByPodName(podName);
        if (app != null) {
            app.addPodEvent(new K8sPodEventInfo(event));
        }
    }

    private K8sSparkClusterApp findCachedAppByPodName(String podName) {
        synchronized (appListLock) {
            for (var app : _cachedApps.values()) {
                var k8sApp = (K8sSparkClusterApp) app;
                if (k8sApp.getPodInfos().containsKey(podName)) {
                    return k8sApp;
                }
            }
            return null;
        }
    }

    // Nodes Informer: cluster-wide (not per-app) node capacity/allocatable/conditions, resolved
    // onto each K8sSparkClusterApp currently running on that node.
    // -----------------------------------------------------------------------------------------------------------------

    protected SharedIndexInformer<Node> createNodeInformer() {
        SharedIndexInformer<Node> informer = k8sClient.nodes().inform(new ResourceEventHandler<Node>() {
            @Override
            public void onAdd(Node obj) {
                onNodeAddOrUpdate(obj);
            }

            @Override
            public void onUpdate(Node oldObj, Node newObj) {
                onNodeAddOrUpdate(newObj);
            }

            @Override
            public void onDelete(Node obj, boolean deletedFinalStateUnknown) {
                onNodeDelete(obj);
            }
        });
        informer.start();
        return informer;
    }

    protected void onNodeAddOrUpdate(Node node) {
        var nodeInfo = new K8sNodeInfo(node);
        synchronized (appListLock) {
            _cachedNodes.put(nodeInfo.getNodeName(), nodeInfo);
            for (var app : _cachedApps.values()) {
                ((K8sSparkClusterApp) app).syncNode(nodeInfo);
            }
        }
    }

    protected void onNodeDelete(Node node) {
        if (node.getMetadata() == null) {
            return;
        }
        synchronized (appListLock) {
            _cachedNodes.remove(node.getMetadata().getName());
        }
    }

    @Override
    public List<K8sNodeInfo> listK8sNodes() {
        synchronized (appListLock) {
            return new ArrayList<>(_cachedNodes.values());
        }
    }

    protected static AbstractRemoteDir createEventLogDir(String eventLogDirUri, SparkClusterConfProperties src) {
        if (eventLogDirUri.startsWith("abfs://") || eventLogDirUri.startsWith("abfss://")) {
            String accountUrl = Objects.requireNonNull(src.getAdlsAccountUrl(),
                    "adlsAccountUrl is required for eventLogDirUri scheme abfs(s)://: " + eventLogDirUri);
            String fileSystemName = Objects.requireNonNull(src.getAdlsFileSystemName(),
                    "adlsFileSystemName is required for eventLogDirUri scheme abfs(s)://: " + eventLogDirUri);
            String dirPath = extractAdlsDirPath(eventLogDirUri);
            var credential = new DefaultAzureCredentialBuilder().build();
            return AdlsGen2RemoteDir.create(accountUrl, fileSystemName, dirPath, credential);
        }
        // default: delegate to Hadoop FileSystem (hdfs://, s3a://, ...)
        return HadoopRemoteDir.create(eventLogDirUri, new Configuration());
    }

    private static String extractAdlsDirPath(String eventLogDirUri) {
        // ex: abfss://<filesystem>@<account>.dfs.core.windows.net/some/dir -> "some/dir"
        int idx = eventLogDirUri.indexOf(".dfs.core.windows.net");
        if (idx < 0) {
            return "";
        }
        int pathStart = eventLogDirUri.indexOf('/', idx);
        if (pathStart < 0 || pathStart + 1 >= eventLogDirUri.length()) {
            return "";
        }
        return eventLogDirUri.substring(pathStart + 1);
    }

    protected static KubernetesClient createKubernetesClient(SparkClusterConfProperties src) {
        Config config = Config.autoConfigure(src.getK8sContext());
        if (src.getK8sNamespace() != null) {
            config.setNamespace(src.getK8sNamespace());
        }
        return new KubernetesClientBuilder().withConfig(config).build();
    }

    // -----------------------------------------------------------------------------------------------------------------

    @Override
    public List<SparkClusterApp> listApps() {
        // app discovery/removal is driven in real time by the SparkApplication Informer
        // (see onSparkApplicationAddOrUpdate/onSparkApplicationDelete), not by polling here.
        synchronized (appListLock) {
            return new ArrayList<>(_cachedApps.values());
        }
    }

    @Override
    public List<K8sAppPodInfo> listK8sPods() {
        List<K8sAppPodInfo> res = new ArrayList<>();
        synchronized (appListLock) {
            for (var app : _cachedApps.values()) {
                var k8sApp = (K8sSparkClusterApp) app;
                for (var podInfo : k8sApp.getPodInfos().values()) {
                    res.add(new K8sAppPodInfo(k8sApp.appName, podInfo));
                }
            }
        }
        return res;
    }

    public ExecutorThreadsDumpDTO getExecutorThreadsDump(K8sSparkClusterApp app, String executorId) {
        return executorThreadsService.getExecutorThreadsDump(app, executorId);
    }

    public List<ExecutorThreadsDumpDTO> getAllExecutorsThreadsDump(K8sSparkClusterApp app) {
        return executorThreadsService.getAllExecutorsThreadsDump(app);
    }

    // Periodic sweep: persists the summary of any cached app that has reached a terminal
    // k8s state and isn't already persisted. Acts as a safety net alongside per-app polling
    // (see K8sSparkClusterApp.startPolling()) for apps whose poller stopped/errored before
    // persistence happened, or that were discovered already-terminal.
    // NB: driven explicitly via the shared pollScheduler (started by startBackgroundSweep(),
    // called once by SparkClustersService after construction) - NOT via @Scheduled, since
    // K8sSparkCluster is a plain POJO constructed with `new`, not a Spring-managed bean, so
    // annotation-driven scheduling never actually fires for it.
    // -----------------------------------------------------------------------------------------------------------------

    private volatile ScheduledFuture<?> sweepScheduledFuture;

    /** Idempotent. Schedules {@link #sweepFinishedAppsForPersistence()} on the shared pollScheduler. */
    public void startBackgroundSweep() {
        synchronized (appListLock) {
            if (sweepScheduledFuture != null) {
                return; // idempotent - already started
            }
            sweepScheduledFuture = pollScheduler.scheduleWithFixedDelay(
                    this::sweepFinishedAppsForPersistence, appSummaryMinSaveIntervalMillis, appSummaryMinSaveIntervalMillis, TimeUnit.MILLISECONDS);
        }
    }

    public void sweepFinishedAppsForPersistence() {
        if (summaryOutputDir == null) {
            return;
        }
        for (var app : listApps()) {
            try {
                ((K8sSparkClusterApp) app).persistSummaryIfFinishedAndNotYetPersisted();
            } catch (Exception ex) {
                log.warn("Failed to persist summary for app {} in cluster {}: {}", app.appName, clusterName, ex.getMessage(), ex);
            }
        }
    }

    @Override
    public List<SparkAppSummaryDTO> listPastDayApps(LocalDate day) {
        if (summaryOutputDir == null) {
            return List.of();
        }
        if (day.equals(LocalDate.now())) {
            // today's dir may still be actively written to by finishing apps: never cache, always re-list
            return K8sSparkAppSummaryStore.listDay(summaryOutputDir, day);
        }
        return _pastDayCache.computeIfAbsent(day, d -> K8sSparkAppSummaryStore.listDay(summaryOutputDir, d));
    }

    public void close() {
        sparkApplicationInformer.close();
        scheduledSparkApplicationInformer.close();
        podInformer.close();
        eventInformer.close();
        nodeInformer.close();
        k8sClient.close();
    }

}
