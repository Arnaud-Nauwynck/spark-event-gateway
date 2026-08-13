package fr.an.spark.gateway.clusters.k8s.resources;

import fr.an.spark.gateway.clusters.k8s.crd.ScheduledSparkApplication;
import fr.an.spark.gateway.clusters.k8s.crd.ScheduledSparkApplicationStatus;
import lombok.Getter;

import java.util.List;

/**
 * Lightweight, immutable snapshot of a {@link ScheduledSparkApplication} CRD (name/namespace,
 * cron schedule, suspend flag, last/next run bookkeeping). Rebuilt (not mutated) each time the
 * source resource is added/updated by the ScheduledSparkApplications Informer.
 */
@Getter
public class K8sScheduledSparkApplicationInfo {

    private final String name;
    private final String namespace;

    private final String schedule;
    private final boolean suspend;
    private final String concurrencyPolicy;

    private final String lastRun;
    private final String lastRunName;
    private final String nextRun;
    private final List<String> pastSuccessfulRunNames;
    private final List<String> pastFailedRunNames;
    private final ScheduledSparkApplicationStatus.ScheduleStateType scheduleState;

    public K8sScheduledSparkApplicationInfo(ScheduledSparkApplication resource) {
        this.name = resource.getMetadata() != null ? resource.getMetadata().getName() : null;
        this.namespace = resource.getMetadata() != null ? resource.getMetadata().getNamespace() : null;

        var spec = resource.getSpec();
        this.schedule = spec != null ? spec.getSchedule() : null;
        this.suspend = spec != null && Boolean.TRUE.equals(spec.getSuspend());
        this.concurrencyPolicy = spec != null ? spec.getConcurrencyPolicy() : null;

        var status = resource.getStatus();
        this.lastRun = status != null ? status.getLastRun() : null;
        this.lastRunName = status != null ? status.getLastRunName() : null;
        this.nextRun = status != null ? status.getNextRun() : null;
        this.pastSuccessfulRunNames = status != null && status.getPastSuccessfulRunNames() != null
                ? List.copyOf(status.getPastSuccessfulRunNames())
                : List.of();
        this.pastFailedRunNames = status != null && status.getPastFailedRunNames() != null
                ? List.copyOf(status.getPastFailedRunNames())
                : List.of();
        this.scheduleState = status != null ? status.getScheduleState() : null;
    }

}
