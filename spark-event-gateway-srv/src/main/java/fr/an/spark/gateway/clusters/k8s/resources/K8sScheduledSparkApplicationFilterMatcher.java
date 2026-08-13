package fr.an.spark.gateway.clusters.k8s.resources;

import fr.an.spark.gateway.dto.clusters.K8sScheduledSparkApplicationFilterDTO;
import fr.an.spark.gateway.dto.clusters.K8sScheduledSparkApplicationSummaryDTO;

/** converts {@link K8sScheduledSparkApplicationInfo} to {@link K8sScheduledSparkApplicationSummaryDTO}, and matches it against a {@link K8sScheduledSparkApplicationFilterDTO}. */
public class K8sScheduledSparkApplicationFilterMatcher {

    private K8sScheduledSparkApplicationFilterMatcher() {
    }

    public static K8sScheduledSparkApplicationSummaryDTO toDTO(String clusterName, K8sScheduledSparkApplicationInfo info) {
        var dto = new K8sScheduledSparkApplicationSummaryDTO();
        dto.clusterName = clusterName;
        dto.name = info.getName();
        dto.namespace = info.getNamespace();
        dto.schedule = info.getSchedule();
        dto.suspend = info.isSuspend();
        dto.concurrencyPolicy = info.getConcurrencyPolicy();
        dto.lastRun = info.getLastRun();
        dto.lastRunName = info.getLastRunName();
        dto.nextRun = info.getNextRun();
        dto.pastSuccessfulRunNames = info.getPastSuccessfulRunNames();
        dto.pastFailedRunNames = info.getPastFailedRunNames();
        dto.scheduleState = info.getScheduleState() != null ? info.getScheduleState().name() : null;
        return dto;
    }

    public static boolean matches(K8sScheduledSparkApplicationSummaryDTO dto, K8sScheduledSparkApplicationFilterDTO filter) {
        if (filter == null) {
            return true;
        }
        if (isNotBlank(filter.nameContains) && !containsIgnoreCase(dto.name, filter.nameContains)) {
            return false;
        }
        if (filter.suspend != null && filter.suspend != dto.suspend) {
            return false;
        }
        return true;
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static boolean containsIgnoreCase(String src, String needle) {
        return src != null && src.toLowerCase().contains(needle.toLowerCase());
    }

}
