package fr.an.spark.gateway.clusters.k8s;

import io.fabric8.kubernetes.api.model.Event;
import lombok.Getter;

/**
 * Lightweight, immutable snapshot of a k8s {@link Event} referencing one of this app's pods
 * (ex: FailedScheduling, OOMKilled, ImagePullBackOff, Pulled, Started, ...).
 */
@Getter
public class K8sPodEventInfo {

    private final String involvedPodName;
    private final String type; // "Normal" or "Warning"
    private final String reason;
    private final String message;
    private final String lastTimestamp;
    private final int count;

    public K8sPodEventInfo(Event event) {
        this.involvedPodName = event.getInvolvedObject() != null ? event.getInvolvedObject().getName() : null;
        this.type = event.getType();
        this.reason = event.getReason();
        this.message = event.getMessage();
        this.lastTimestamp = event.getLastTimestamp();
        this.count = event.getCount() != null ? event.getCount() : 1;
    }

}
