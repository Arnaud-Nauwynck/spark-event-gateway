package fr.an.spark.gateway.dto.eventSummary;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * Per-executor summary, built from {@code SparkListenerExecutorAdded} / {@code SparkListenerExecutorRemoved}
 * events plus the task metrics accumulated for that executor while it was alive.
 */
@NoArgsConstructor @AllArgsConstructor
public class ExecutorSummaryDTO {

    public String executorId;

    public String host;

    public long addTime;
    public long removeTime;
    public String removeReason;

    /** k8s pod name, if running on a K8sSparkCluster (from executor Attributes, ex: "PODNAME"). */
    public String podName;
    /** k8s node name the pod was scheduled on, if known (from executor Attributes, ex: "NODENAME"). */
    public String nodeName;

    public int totalTasks;
    public int completedTasks;
    public int failedTasks;

    public long totalTaskCpuTime;

    public long totalShuffleRead;
    public long totalShuffleWrite;

}
    