package fr.an.spark.gateway.clusters.k8s;

import io.fabric8.kubernetes.api.model.ContainerStatus;
import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.PodCondition;
import io.fabric8.kubernetes.api.model.Quantity;
import lombok.Getter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight, immutable snapshot of the k8s {@link Pod} fields useful for diagnosing a Spark
 * driver/executor pod (phase/conditions, per-container status, resource requests/limits, node).
 * Rebuilt (not mutated) each time the source Pod is added/updated by the Pods Informer.
 */
@Getter
public class K8sPodInfo {

    private final String podName;
    private final String namespace;
    private final String nodeName;

    /** ex: Pending, Running, Succeeded, Failed, Unknown */
    private final String phase;
    private final List<PodCondition> conditions;
    private final List<ContainerStatus> containerStatuses;

    /** sum, over containers, of requested/limit cpu+memory. */
    private final Map<String, Quantity> requests;
    private final Map<String, Quantity> limits;

    public K8sPodInfo(Pod pod) {
        this.podName = pod.getMetadata() != null ? pod.getMetadata().getName() : null;
        this.namespace = pod.getMetadata() != null ? pod.getMetadata().getNamespace() : null;
        this.nodeName = pod.getSpec() != null ? pod.getSpec().getNodeName() : null;
        this.phase = pod.getStatus() != null ? pod.getStatus().getPhase() : null;
        this.conditions = pod.getStatus() != null && pod.getStatus().getConditions() != null
                ? List.copyOf(pod.getStatus().getConditions())
                : List.of();
        this.containerStatuses = pod.getStatus() != null && pod.getStatus().getContainerStatuses() != null
                ? List.copyOf(pod.getStatus().getContainerStatuses())
                : List.of();

        Map<String, Quantity> reqs = new LinkedHashMap<>();
        Map<String, Quantity> lims = new LinkedHashMap<>();
        if (pod.getSpec() != null && pod.getSpec().getContainers() != null) {
            pod.getSpec().getContainers().forEach(c -> {
                if (c.getResources() == null) {
                    return;
                }
                if (c.getResources().getRequests() != null) {
                    reqs.putAll(c.getResources().getRequests());
                }
                if (c.getResources().getLimits() != null) {
                    lims.putAll(c.getResources().getLimits());
                }
            });
        }
        this.requests = Map.copyOf(reqs);
        this.limits = Map.copyOf(lims);
    }

}
