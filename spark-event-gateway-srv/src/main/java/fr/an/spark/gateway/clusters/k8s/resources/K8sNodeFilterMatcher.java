package fr.an.spark.gateway.clusters.k8s.resources;

import fr.an.spark.gateway.dto.clusters.K8sNodeFilterDTO;
import fr.an.spark.gateway.dto.clusters.K8sNodeSummaryDTO;
import fr.an.spark.gateway.dto.clusters.K8sNodeSummaryDTO.K8sNodeConditionDTO;
import io.fabric8.kubernetes.api.model.NodeCondition;
import io.fabric8.kubernetes.api.model.Quantity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** converts {@link K8sNodeInfo} to {@link K8sNodeSummaryDTO}, and matches it against a {@link K8sNodeFilterDTO}. */
public class K8sNodeFilterMatcher {

    private static final List<String> UNHEALTHY_IF_NOT_TRUE = List.of("Ready");

    private K8sNodeFilterMatcher() {
    }

    public static K8sNodeSummaryDTO toDTO(String clusterName, K8sNodeInfo node) {
        var dto = new K8sNodeSummaryDTO();
        dto.clusterName = clusterName;
        dto.nodeName = node.getNodeName();
        dto.capacity = toStringMap(node.getCapacity());
        dto.allocatable = toStringMap(node.getAllocatable());
        dto.conditions = toConditionDTOs(node.getConditions());
        return dto;
    }

    private static Map<String, String> toStringMap(Map<String, Quantity> src) {
        Map<String, String> res = new LinkedHashMap<>();
        if (src != null) {
            src.forEach((k, v) -> res.put(k, v != null ? v.toString() : null));
        }
        return res;
    }

    private static List<K8sNodeConditionDTO> toConditionDTOs(List<NodeCondition> conditions) {
        List<K8sNodeConditionDTO> res = new ArrayList<>();
        if (conditions != null) {
            for (var c : conditions) {
                res.add(new K8sNodeConditionDTO(c.getType(), c.getStatus(), c.getReason(), c.getMessage(),
                        c.getLastTransitionTime(), c.getLastHeartbeatTime()));
            }
        }
        return res;
    }

    public static boolean matches(K8sNodeSummaryDTO node, K8sNodeFilterDTO filter) {
        if (filter == null) {
            return true;
        }
        if (isNotBlank(filter.nodeNameContains)
                && (node.nodeName == null || !node.nodeName.toLowerCase().contains(filter.nodeNameContains.toLowerCase()))) {
            return false;
        }
        if (Boolean.TRUE.equals(filter.onlyUnhealthy) && !isUnhealthy(node)) {
            return false;
        }
        return true;
    }

    private static boolean isUnhealthy(K8sNodeSummaryDTO node) {
        if (node.conditions == null) {
            return false;
        }
        for (var c : node.conditions) {
            boolean expectedTrue = UNHEALTHY_IF_NOT_TRUE.contains(c.type);
            boolean isTrue = "True".equalsIgnoreCase(c.status);
            if (expectedTrue != isTrue) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

}
