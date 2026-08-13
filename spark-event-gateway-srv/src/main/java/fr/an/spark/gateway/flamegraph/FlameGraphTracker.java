package fr.an.spark.gateway.flamegraph;

import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClustersService;
import fr.an.spark.gateway.clusters.k8s.K8sSparkCluster;
import fr.an.spark.gateway.clusters.k8s.K8sSparkClusterApp;
import fr.an.spark.gateway.dto.executor.ExecutorThreadsDumpDTO;
import fr.an.spark.gateway.dto.executor.ThreadDumpDTO;
import fr.an.spark.gateway.dto.executor.ThreadMethodDTO;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphDetailDTO;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphNodeDTO;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphStatus;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphSummaryDTO;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ScheduledFuture;

/**
 * Periodically polls all executors' and the driver's live thread dumps for one Spark app, and
 * merges each sampled stack trace into one of two in-memory flame graph trees - {@link #executorsRoot}
 * (all non-driver executors, merged together) and {@link #driverRoot} (the driver, kept separate since
 * it runs different code and is a single instance) - each following the usual flame graph / collapsed
 * stack folding convention: a root node's children are outermost stack frames, and so on down to each
 * thread's leaf frame.
 * </p>
 * Owned and driven by {@link FlameGraphTrackerService}, which schedules {@link #poll} at
 * {@link #pollIntervalMillis} while status is RUNNING, and persists both trees to a JSON file
 * after every poll.
 */
@Slf4j
@Getter
public class FlameGraphTracker {

    private static final String DRIVER_EXECUTOR_ID = "driver";

    public final String name;
    public final String clusterName;
    public final String sparkAppName;
    public final long pollIntervalMillis;
    public final long createdAtEpochMillis;

    private volatile FlameGraphStatus status = FlameGraphStatus.STOPPED;
    private volatile long sampleCount;
    private volatile long lastPolledAtEpochMillis;
    private volatile String lastErrorMessage;

    public final FlameGraphNodeDTO executorsRoot;
    public final FlameGraphNodeDTO driverRoot;

    /** owned by {@code FlameGraphTrackerService}: the currently scheduled poll task, if RUNNING. */
    volatile ScheduledFuture<?> scheduledFuture;

    public FlameGraphTracker(String name, String clusterName, String sparkAppName, long pollIntervalMillis) {
        this(name, clusterName, sparkAppName, pollIntervalMillis, System.currentTimeMillis(),
                newRootNode(), newRootNode(), 0, 0, null);
    }

    public FlameGraphTracker(String name, String clusterName, String sparkAppName, long pollIntervalMillis,
                              long createdAtEpochMillis, FlameGraphNodeDTO executorsRoot, FlameGraphNodeDTO driverRoot,
                              long sampleCount, long lastPolledAtEpochMillis, String lastErrorMessage) {
        this.name = name;
        this.clusterName = clusterName;
        this.sparkAppName = sparkAppName;
        this.pollIntervalMillis = pollIntervalMillis;
        this.createdAtEpochMillis = createdAtEpochMillis;
        this.executorsRoot = (executorsRoot != null) ? executorsRoot : newRootNode();
        this.driverRoot = (driverRoot != null) ? driverRoot : newRootNode();
        this.sampleCount = sampleCount;
        this.lastPolledAtEpochMillis = lastPolledAtEpochMillis;
        this.lastErrorMessage = lastErrorMessage;
    }

    private static FlameGraphNodeDTO newRootNode() {
        return new FlameGraphNodeDTO("root", 0, new LinkedHashMap<>());
    }

    void setStatus(FlameGraphStatus status) {
        this.status = status;
    }

    /** Queries live thread dumps for this tracker's app and merges them into {@link #executorsRoot}/{@link #driverRoot}. Called by the scheduler. */
    public synchronized void poll(SparkClustersService clustersService) {
        try {
            SparkCluster cluster = clustersService.getCluster(clusterName);
            if (!(cluster instanceof K8sSparkCluster k8sCluster)) {
                throw new IllegalStateException("Not a k8s Spark cluster: " + clusterName);
            }
            var app = clustersService.getClusterApp(clusterName, sparkAppName);
            if (!(app instanceof K8sSparkClusterApp k8sApp)) {
                throw new IllegalStateException("Not a k8s Spark app: " + clusterName + "/" + sparkAppName);
            }
            List<ExecutorThreadsDumpDTO> executorDumps = k8sCluster.getAllExecutorsThreadsDump(k8sApp);
            for (ExecutorThreadsDumpDTO executorDump : executorDumps) {
                if (executorDump.threads == null) {
                    continue;
                }
                FlameGraphNodeDTO targetRoot = DRIVER_EXECUTOR_ID.equals(executorDump.executorId) ? driverRoot : executorsRoot;
                for (ThreadDumpDTO thread : executorDump.threads) {
                    mergeSample(targetRoot, thread);
                    sampleCount++;
                }
            }
            lastPolledAtEpochMillis = System.currentTimeMillis();
            lastErrorMessage = null;
        } catch (Exception ex) {
            lastErrorMessage = ex.getMessage();
            log.warn("FlameGraphTracker {}: poll failed for {}/{}: {}", name, clusterName, sparkAppName, ex.getMessage(), ex);
        }
    }

    /** Folds one thread's stack trace (outermost frame first) into the tree, incrementing counts along the path. */
    private static void mergeSample(FlameGraphNodeDTO root, ThreadDumpDTO thread) {
        List<ThreadMethodDTO> stackTrace = thread.stackTrace;
        root.count++;
        if (stackTrace == null || stackTrace.isEmpty()) {
            return;
        }
        FlameGraphNodeDTO current = root;
        for (int i = stackTrace.size() - 1; i >= 0; i--) {
            String frameName = frameName(stackTrace.get(i));
            current = current.children.computeIfAbsent(frameName, n -> new FlameGraphNodeDTO(n, 0, new LinkedHashMap<>()));
            current.count++;
        }
    }

    private static String frameName(ThreadMethodDTO f) {
        return (f.className != null ? f.className : "?") + "." + (f.methodName != null ? f.methodName : "?");
    }

    public FlameGraphSummaryDTO toSummaryDTO() {
        return new FlameGraphSummaryDTO(name, clusterName, sparkAppName, pollIntervalMillis, status,
                sampleCount, executorsRoot.count, driverRoot.count, createdAtEpochMillis, lastPolledAtEpochMillis, lastErrorMessage);
    }

    public FlameGraphDetailDTO toDetailDTO() {
        return new FlameGraphDetailDTO(toSummaryDTO(), executorsRoot, driverRoot);
    }

}
