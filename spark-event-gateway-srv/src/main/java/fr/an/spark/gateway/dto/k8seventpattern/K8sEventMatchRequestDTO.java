package fr.an.spark.gateway.dto.k8seventpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.Map;

/** One k8s Event to classify against persisted {@link K8sEventPatternDTO}s - a lightweight probe. */
@NoArgsConstructor @AllArgsConstructor
public class K8sEventMatchRequestDTO {

    /** caller-supplied correlation key, echoed back unchanged in the match result. */
    public String eventKey;

    public String type;

    public String reason;

    public String message;

    public String involvedObjectKind;

    public String involvedObjectName;

    public Map<String, String> labels;

}
