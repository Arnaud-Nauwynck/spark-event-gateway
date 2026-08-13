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
 * Periodically polls all executors' (+ driver's) live thread dumps for one Spark app, and merges
 * each sampled stack trace into a single, in-memory flame graph tree ({@link #root}: root node's
 * children are outermost stack frames, and so on down to each thread's leaf frame - the same
 * folding convention as a typical flame graph / collapsed stack).
 * </p>
 * Owned and driven by {@link FlameGraphTrackerService}, which schedules {@link #poll} at
 * {@link #pollIntervalMillis} while status is RUNNING, and persists {@link #root} to a JSON file
 * after every poll.
 */
@Slf4j
@Getter
public class FlameGraphTracker {

    public final String name;
    public final String clusterName;
    public final String sparkAppName;
    public final long pollIntervalMillis;
    public final long createdAtEpochMillis;

    private volatile FlameGraphStatus status = FlameGraphStatus.STOPPED;
    private volatile long sampleCount;
    private volatile long lastPolledAtEpochMillis;
    private volatile String lastErrorMessage;

    public final FlameGraphNodeDTO root;

    /** owned by {@code FlameGraphTrackerService}: the currently scheduled poll task, if RUNNING. */
    volatile ScheduledFuture<?> scheduledFuture;

    public FlameGraphTracker(String name, String clusterName, String sparkAppName, long pollIntervalMillis) {
        this(name, clusterName, sparkAppName, pollIntervalMillis, System.currentTimeMillis(), new FlameGraphNodeDTO("root", 0, new LinkedHashMap<>()), 0, 0, null);
    }

    public FlameGraphTracker(String name, String clusterName, String sparkAppName, long pollIntervalMillis,
                              long createdAtEpochMillis, FlameGraphNodeDTO root, long sampleCount,
                              long lastPolledAtEpochMillis, String lastErrorMessage) {
        this.name = name;
        this.clusterName = clusterName;
        this.sparkAppName = sparkAppName;
        this.pollIntervalMillis = pollIntervalMillis;
        this.createdAtEpochMillis = createdAtEpochMillis;
        this.root = (root != null) ? root : new FlameGraphNodeDTO("root", 0, new LinkedHashMap<>());
        this.sampleCount = sampleCount;
        this.lastPolledAtEpochMillis = lastPolledAtEpochMillis;
        this.lastErrorMessage = lastErrorMessage;
    }

    void setStatus(FlameGraphStatus status) {
        this.status = status;
    }

    /** Queries live thread dumps for this tracker's app and merges them into {@link #root}. Called by the scheduler. */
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
                for (ThreadDumpDTO thread : executorDump.threads) {
                    mergeSample(root, thread);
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
        long total = root.count;
        return new FlameGraphSummaryDTO(name, clusterName, sparkAppName, pollIntervalMillis, status,
                sampleCount, total, createdAtEpochMillis, lastPolledAtEpochMillis, lastErrorMessage);
    }

    public FlameGraphDetailDTO toDetailDTO() {
        return new FlameGraphDetailDTO(toSummaryDTO(), root);
    }

}
