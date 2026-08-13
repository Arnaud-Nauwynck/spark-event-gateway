package fr.an.spark.gateway.eventTrackers;

import fr.an.spark.gateway.eventlog.model.SparkEvent.SparkListenerJobStart;
import fr.an.spark.gateway.eventlog.model.StageInfo;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Best-effort tracking of when a stage's shuffle output is no longer needed by any known consumer
 * stage, so {@link ExecutorTracker#shuffleDiskUsedEstimate} can be decremented.
 *
 * <p>The Spark event log has no "shuffle file deleted"/"shuffle unregistered" event: real shuffle file
 * cleanup happens later, driven by JVM GC of the shuffle dependency (via Spark's ContextCleaner), which
 * is not observable here. As an approximation, this class uses {@link StageInfo#parentIds} (available
 * upfront for a whole job from {@link SparkListenerJobStart#stageInfos}) to detect when all stages
 * depending on a given parent stage have completed, and treats that as "the parent's shuffle output is
 * likely no longer needed".
 *
 * <p>Known gaps (estimate, not ground truth):
 * <ul>
 *   <li>shuffle output reused across multiple jobs is not accounted for: this only looks at
 *       parent/child stage relations declared within a single job's DAG;</li>
 *   <li>does not reflect the actual (GC-driven) timing of when Spark deletes shuffle files on disk.</li>
 * </ul>
 */
class ShuffleStageAccounting {

    private static class StageShuffleWrites {
        final Set<Integer> pendingChildStageIds = new HashSet<>();
        final Map<String, Long> writtenBytesByExecutorId = new HashMap<>();
    }

    private final Map<Integer, StageShuffleWrites> byStageId = new HashMap<>();

    /** Register a job's full stage DAG (called on job start) so parent/child relations are known upfront. */
    void onJobStart(SparkListenerJobStart event) {
        for (StageInfo stageInfo : event.stageInfos) {
            if (stageInfo.parentIds != null) {
                for (int parentId : stageInfo.parentIds) {
                    stageShuffleWrites(parentId).pendingChildStageIds.add(stageInfo.stageId);
                }
            }
        }
    }

    /** Record shuffle bytes written by an executor for a stage (called on task end). */
    void addShuffleWrite(int stageId, String executorId, long bytesWritten) {
        if (bytesWritten <= 0L) {
            return;
        }
        var stage = stageShuffleWrites(stageId);
        stage.writtenBytesByExecutorId.merge(executorId, bytesWritten, Long::sum);
    }

    /**
     * Called on stage completion: for each parent of the completed stage, if all of that parent's
     * known child stages have now completed, treat the parent's shuffle output as freed and invoke
     * {@code onShuffleFreed} with (executorId, bytes) for each executor that wrote it.
     */
    void onStageCompleted(StageInfo completedStageInfo, BiConsumer<String, Long> onShuffleFreed) {
        if (completedStageInfo.parentIds == null) {
            return;
        }
        for (int parentId : completedStageInfo.parentIds) {
            var parent = byStageId.get(parentId);
            if (parent == null) {
                continue;
            }
            parent.pendingChildStageIds.remove(completedStageInfo.stageId);
            if (parent.pendingChildStageIds.isEmpty()) {
                parent.writtenBytesByExecutorId.forEach(onShuffleFreed);
                byStageId.remove(parentId);
            }
        }
    }

    private StageShuffleWrites stageShuffleWrites(int stageId) {
        return byStageId.computeIfAbsent(stageId, id -> new StageShuffleWrites());
    }

}
