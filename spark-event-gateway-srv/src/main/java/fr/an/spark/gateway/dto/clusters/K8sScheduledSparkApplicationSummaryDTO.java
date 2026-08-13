package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO summarizing a k8s ScheduledSparkApplication, built from
 * {@code fr.an.spark.gateway.clusters.k8s.resources.K8sScheduledSparkApplicationInfo}.
 */
@NoArgsConstructor @AllArgsConstructor
public class K8sScheduledSparkApplicationSummaryDTO {

    public String clusterName;

    public String name;
    public String namespace;

    /** standard cron expression, ex: "@every 1h", "0 0 * * *" */
    public String schedule;
    public boolean suspend;
    /** "Allow", "Forbid", or "Replace" */
    public String concurrencyPolicy;

    public String lastRun;
    public String lastRunName;
    public String nextRun;
    public List<String> pastSuccessfulRunNames;
    public List<String> pastFailedRunNames;
    /** ex: "NEW", "VALIDATING", "SCHEDULED", "FAILED_VALIDATION", "UNKNOWN" */
    public String scheduleState;

}
