package fr.an.spark.gateway.clusters.k8s.resources;

import io.fabric8.kubernetes.api.model.Node;
import io.fabric8.kubernetes.api.model.NodeCondition;
import io.fabric8.kubernetes.api.model.Quantity;
import lombok.Getter;

import java.util.List;
import java.util.Map;

/**
 * Lightweight, immutable snapshot of the k8s {@link Node} fields useful for diagnosing where a
 * Spark driver/executor pod is scheduled (capacity/allocatable resources, Ready/MemoryPressure/...
 * conditions). Rebuilt (not mutated) each time the source Node is added/updated by the Nodes Informer.
 */
@Getter
public class K8sNodeInfo {

    private final String nodeName;
    private final Map<String, Quantity> capacity;
    private final Map<String, Quantity> allocatable;
    private final List<NodeCondition> conditions;

    public K8sNodeInfo(Node node) {
        this.nodeName = node.getMetadata() != null ? node.getMetadata().getName() : null;
        this.capacity = node.getStatus() != null && node.getStatus().getCapacity() != null
                ? Map.copyOf(node.getStatus().getCapacity())
                : Map.of();
        this.allocatable = node.getStatus() != null && node.getStatus().getAllocatable() != null
                ? Map.copyOf(node.getStatus().getAllocatable())
                : Map.of();
        this.conditions = node.getStatus() != null && node.getStatus().getConditions() != null
                ? List.copyOf(node.getStatus().getConditions())
                : List.of();
    }

}
