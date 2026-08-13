package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * DTO summarizing a k8s driver/executor Pod, built from {@code fr.an.spark.gateway.clusters.k8s.resources.K8sPodInfo}.
 */
@NoArgsConstructor @AllArgsConstructor
public class K8sPodSummaryDTO {

    public String clusterName;

    public String sparkAppName;

    public String podName;
    public String namespace;
    public String nodeName;

    /** ex: Pending, Running, Succeeded, Failed, Unknown */
    public String phase;

    public List<K8sPodConditionDTO> conditions;
    public List<K8sPodContainerStatusDTO> containerStatuses;

    /** sum, over containers, of requested/limit cpu+memory. ex: {"cpu": "1", "memory": "2Gi"} */
    public Map<String, String> requests;
    public Map<String, String> limits;

    @NoArgsConstructor @AllArgsConstructor
    public static class K8sPodConditionDTO {
        /** ex: "PodScheduled", "Initialized", "ContainersReady", "Ready" */
        public String type;
        /** "True", "False", or "Unknown" */
        public String status;
        public String reason;
        public String message;
        public String lastTransitionTime;
    }

    @NoArgsConstructor @AllArgsConstructor
    public static class K8sPodContainerStatusDTO {
        public String name;
        public boolean ready;
        public int restartCount;
        /** ex: "running", "waiting", "terminated" */
        public String state;
        /** reason for waiting/terminated state, ex: "ImagePullBackOff", "OOMKilled", "Error" */
        public String reason;
    }

}
