package fr.an.spark.gateway.k8seventpattern;

import fr.an.spark.gateway.dto.k8seventpattern.K8sEventMatchRequestDTO;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventPatternDTO;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Stateless matching of {@link K8sEventPatternDTO}s against {@link K8sEventMatchRequestDTO}s. */
public class K8sEventPatternMatcher {

    private K8sEventPatternMatcher() {
    }

    /** First rule (in list order) matching {@code req}, or null if none do. */
    public static K8sEventPatternDTO findFirstMatch(List<K8sEventPatternDTO> patterns, K8sEventMatchRequestDTO req) {
        for (var pattern : patterns) {
            if (matches(pattern, req)) {
                return pattern;
            }
        }
        return null;
    }

    public static boolean matches(K8sEventPatternDTO pattern, K8sEventMatchRequestDTO req) {
        boolean hasTypeCriterion = isNotBlank(pattern.typeRegex);
        boolean hasReasonCriterion = isNotBlank(pattern.reasonRegex);
        boolean hasMessageCriterion = isNotBlank(pattern.messageRegex);
        boolean hasKindCriterion = isNotBlank(pattern.involvedObjectKindRegex);
        boolean hasNameCriterion = isNotBlank(pattern.involvedObjectNameRegex);
        boolean hasLabelCriterion = isNotBlank(pattern.labelKeyRegex) || isNotBlank(pattern.labelValueRegex);
        if (!hasTypeCriterion && !hasReasonCriterion && !hasMessageCriterion
                && !hasKindCriterion && !hasNameCriterion && !hasLabelCriterion) {
            return false; // rule with no criteria configured never matches
        }
        if (hasTypeCriterion && !safeFind(pattern.typeRegex, req.type)) {
            return false;
        }
        if (hasReasonCriterion && !safeFind(pattern.reasonRegex, req.reason)) {
            return false;
        }
        if (hasMessageCriterion && !safeFind(pattern.messageRegex, req.message)) {
            return false;
        }
        if (hasKindCriterion && !safeFind(pattern.involvedObjectKindRegex, req.involvedObjectKind)) {
            return false;
        }
        if (hasNameCriterion && !safeFind(pattern.involvedObjectNameRegex, req.involvedObjectName)) {
            return false;
        }
        if (hasLabelCriterion && !matchesAnyLabel(pattern, req.labels)) {
            return false;
        }
        return true;
    }

    private static boolean matchesAnyLabel(K8sEventPatternDTO pattern, Map<String, String> labels) {
        if (labels == null || labels.isEmpty()) {
            return false;
        }
        for (var entry : labels.entrySet()) {
            if (isNotBlank(pattern.labelKeyRegex) && !safeFind(pattern.labelKeyRegex, entry.getKey())) {
                continue;
            }
            if (isNotBlank(pattern.labelValueRegex) && !safeFind(pattern.labelValueRegex, entry.getValue())) {
                continue;
            }
            return true;
        }
        return false;
    }

    private static boolean safeFind(String regex, String text) {
        if (text == null) {
            return false;
        }
        try {
            return Pattern.compile(regex).matcher(text).find();
        } catch (PatternSyntaxException ex) {
            return false; // invalid regex: never matches, rather than failing the whole request
        }
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

}
