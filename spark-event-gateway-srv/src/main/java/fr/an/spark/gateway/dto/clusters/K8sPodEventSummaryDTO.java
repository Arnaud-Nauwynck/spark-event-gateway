package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * DTO mirroring {@code fr.an.spark.gateway.clusters.k8s.resources.K8sPodEventInfo}: a k8s Event
 * (ex: FailedScheduling, OOMKilled, ImagePullBackOff, Pulled, Started, ...) referencing one of a
 * Spark app's driver/executor pods.
 */
@NoArgsConstructor @AllArgsConstructor
public class K8sPodEventSummaryDTO {

    public String involvedPodName;
    public String type; // "Normal" or "Warning"
    public String reason;
    public String message;
    public String lastTimestamp;
    public int count;

}
