package fr.an.spark.gateway.dto.k8seventpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/** The rule (if any) matching one {@code K8sEventMatchRequestDTO}, as resolved by {@code K8sEventPatternMatcher}. */
@NoArgsConstructor @AllArgsConstructor
public class K8sEventPatternMatchDTO {

    public String eventKey;

    /** null if no configured rule matched this event. */
    public K8sEventPatternDTO matchedPattern;

}
