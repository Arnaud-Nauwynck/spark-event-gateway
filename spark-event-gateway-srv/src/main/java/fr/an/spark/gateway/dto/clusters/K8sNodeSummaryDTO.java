package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * DTO summarizing a k8s Node, built from {@code fr.an.spark.gateway.clusters.k8s.resources.K8sNodeInfo}.
 */
@NoArgsConstructor @AllArgsConstructor
public class K8sNodeSummaryDTO {

    public String clusterName;

    public String nodeName;

    /** ex: {"cpu": "8", "memory": "32925976Ki", "pods": "110"} */
    public Map<String, String> capacity;

    /** ex: {"cpu": "7910m", "memory": "30Gi", "pods": "110"} */
    public Map<String, String> allocatable;

    public List<K8sNodeConditionDTO> conditions;

    @NoArgsConstructor @AllArgsConstructor
    public static class K8sNodeConditionDTO {
        /** ex: "Ready", "MemoryPressure", "DiskPressure", "PIDPressure", "NetworkUnavailable" */
        public String type;
        /** "True", "False", or "Unknown" */
        public String status;
        public String reason;
        public String message;
        public String lastTransitionTime;
        public String lastHeartbeatTime;
    }

}
