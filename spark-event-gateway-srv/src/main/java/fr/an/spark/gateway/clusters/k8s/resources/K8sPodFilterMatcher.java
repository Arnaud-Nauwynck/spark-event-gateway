package fr.an.spark.gateway.clusters.k8s.resources;

import fr.an.spark.gateway.dto.clusters.K8sPodFilterDTO;
import fr.an.spark.gateway.dto.clusters.K8sPodSummaryDTO;
import fr.an.spark.gateway.dto.clusters.K8sPodSummaryDTO.K8sPodConditionDTO;
import fr.an.spark.gateway.dto.clusters.K8sPodSummaryDTO.K8sPodContainerStatusDTO;
import io.fabric8.kubernetes.api.model.ContainerStatus;
import io.fabric8.kubernetes.api.model.PodCondition;
import io.fabric8.kubernetes.api.model.Quantity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** converts {@link K8sPodInfo} to {@link K8sPodSummaryDTO}, and matches it against a {@link K8sPodFilterDTO}. */
public class K8sPodFilterMatcher {

    private K8sPodFilterMatcher() {
    }

    public static K8sPodSummaryDTO toDTO(String clusterName, K8sAppPodInfo appPod) {
        K8sPodInfo pod = appPod.podInfo();
        var dto = new K8sPodSummaryDTO();
        dto.clusterName = clusterName;
        dto.sparkAppName = appPod.sparkAppName();
        dto.podName = pod.getPodName();
        dto.namespace = pod.getNamespace();
        dto.nodeName = pod.getNodeName();
        dto.phase = pod.getPhase();
        dto.conditions = toConditionDTOs(pod.getConditions());
        dto.containerStatuses = toContainerStatusDTOs(pod.getContainerStatuses());
        dto.requests = toStringMap(pod.getRequests());
        dto.limits = toStringMap(pod.getLimits());
        return dto;
    }

    private static Map<String, String> toStringMap(Map<String, Quantity> src) {
        Map<String, String> res = new LinkedHashMap<>();
        if (src != null) {
            src.forEach((k, v) -> res.put(k, v != null ? v.toString() : null));
        }
        return res;
    }

    private static List<K8sPodConditionDTO> toConditionDTOs(List<PodCondition> conditions) {
        List<K8sPodConditionDTO> res = new ArrayList<>();
        if (conditions != null) {
            for (var c : conditions) {
                res.add(new K8sPodConditionDTO(c.getType(), c.getStatus(), c.getReason(), c.getMessage(), c.getLastTransitionTime()));
            }
        }
        return res;
    }

    private static List<K8sPodContainerStatusDTO> toContainerStatusDTOs(List<ContainerStatus> containerStatuses) {
        List<K8sPodContainerStatusDTO> res = new ArrayList<>();
        if (containerStatuses != null) {
            for (var cs : containerStatuses) {
                boolean ready = Boolean.TRUE.equals(cs.getReady());
                int restartCount = cs.getRestartCount() != null ? cs.getRestartCount() : 0;
                String state = "unknown";
                String reason = null;
                var containerState = cs.getState();
                if (containerState != null) {
                    if (containerState.getRunning() != null) {
                        state = "running";
                    } else if (containerState.getWaiting() != null) {
                        state = "waiting";
                        reason = containerState.getWaiting().getReason();
                    } else if (containerState.getTerminated() != null) {
                        state = "terminated";
                        reason = containerState.getTerminated().getReason();
                    }
                }
                res.add(new K8sPodContainerStatusDTO(cs.getName(), ready, restartCount, state, reason));
            }
        }
        return res;
    }

    public static boolean matches(K8sPodSummaryDTO pod, K8sPodFilterDTO filter) {
        if (filter == null) {
            return true;
        }
        if (isNotBlank(filter.podNameContains) && !containsIgnoreCase(pod.podName, filter.podNameContains)) {
            return false;
        }
        if (isNotBlank(filter.nodeNameContains) && !containsIgnoreCase(pod.nodeName, filter.nodeNameContains)) {
            return false;
        }
        if (isNotBlank(filter.sparkAppNameContains) && !containsIgnoreCase(pod.sparkAppName, filter.sparkAppNameContains)) {
            return false;
        }
        if (isNotBlank(filter.phase) && !filter.phase.equalsIgnoreCase(pod.phase)) {
            return false;
        }
        if (Boolean.TRUE.equals(filter.onlyUnhealthy) && !isUnhealthy(pod)) {
            return false;
        }
        return true;
    }

    private static boolean isUnhealthy(K8sPodSummaryDTO pod) {
        if (pod.containerStatuses == null || pod.containerStatuses.isEmpty()) {
            return false;
        }
        for (var cs : pod.containerStatuses) {
            if (!cs.ready || !"running".equals(cs.state)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static boolean containsIgnoreCase(String src, String needle) {
        return src != null && src.toLowerCase().contains(needle.toLowerCase());
    }

}
