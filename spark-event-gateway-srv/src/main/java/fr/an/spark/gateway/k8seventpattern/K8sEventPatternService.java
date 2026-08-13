package fr.an.spark.gateway.k8seventpattern;

import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventMatchRequestDTO;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventPatternCreateDTO;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventPatternDTO;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventPatternMatchDTO;
import fr.an.spark.gateway.utils.LsUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * CRUD registry of user-defined {@link K8sEventPatternDTO}s, persisted as a single json file
 * (see {@link K8sEventPatternStore}). Patterns match recurring k8s Events (by type/reason/message/
 * involved object/labels) with a user comment, category, severity, and a "canIgnoreEvent" flag.
 */
@Service
public class K8sEventPatternService {

    private final K8sEventPatternStore store;

    private final Object lock = new Object();

    // @GuardedBy("lock")
    private final List<K8sEventPatternDTO> patterns;

    @Autowired
    public K8sEventPatternService(SparkEventAppConfigurationProperties appProps) {
        this.store = new K8sEventPatternStore(new File(appProps.getK8sEventPatternFile()));
        this.patterns = new ArrayList<>(store.readAll());
    }

    public List<K8sEventPatternDTO> list() {
        synchronized (lock) {
            return new ArrayList<>(patterns);
        }
    }

    public K8sEventPatternDTO get(String id) {
        synchronized (lock) {
            var pattern = findById(id);
            if (pattern == null) {
                throw new IllegalArgumentException("No K8sEventPattern with id: " + id);
            }
            return pattern;
        }
    }

    public K8sEventPatternDTO create(K8sEventPatternCreateDTO req) {
        validate(req);
        synchronized (lock) {
            long now = System.currentTimeMillis();
            var pattern = new K8sEventPatternDTO(UUID.randomUUID().toString(),
                    req.name, req.typeRegex, req.reasonRegex, req.messageRegex,
                    req.involvedObjectKindRegex, req.involvedObjectNameRegex,
                    req.labelKeyRegex, req.labelValueRegex,
                    req.userComment, req.userCategory, req.userSeverity, req.canIgnoreEvent,
                    now, now);
            patterns.add(pattern);
            persist();
            return pattern;
        }
    }

    public K8sEventPatternDTO update(String id, K8sEventPatternCreateDTO req) {
        validate(req);
        synchronized (lock) {
            var pattern = findById(id);
            if (pattern == null) {
                throw new IllegalArgumentException("No K8sEventPattern with id: " + id);
            }
            pattern.name = req.name;
            pattern.typeRegex = req.typeRegex;
            pattern.reasonRegex = req.reasonRegex;
            pattern.messageRegex = req.messageRegex;
            pattern.involvedObjectKindRegex = req.involvedObjectKindRegex;
            pattern.involvedObjectNameRegex = req.involvedObjectNameRegex;
            pattern.labelKeyRegex = req.labelKeyRegex;
            pattern.labelValueRegex = req.labelValueRegex;
            pattern.userComment = req.userComment;
            pattern.userCategory = req.userCategory;
            pattern.userSeverity = req.userSeverity;
            pattern.canIgnoreEvent = req.canIgnoreEvent;
            pattern.updatedAtEpochMillis = System.currentTimeMillis();
            persist();
            return pattern;
        }
    }

    public void delete(String id) {
        synchronized (lock) {
            boolean removed = patterns.removeIf(p -> p.id.equals(id));
            if (!removed) {
                throw new IllegalArgumentException("No K8sEventPattern with id: " + id);
            }
            persist();
        }
    }

    /** Classifies each given k8s Event against all patterns (first match wins, in list order). */
    public List<K8sEventPatternMatchDTO> classify(List<K8sEventMatchRequestDTO> reqs) {
        synchronized (lock) {
            List<K8sEventPatternDTO> snapshot = new ArrayList<>(patterns);
            return LsUtils.map(reqs, req -> new K8sEventPatternMatchDTO(
                    req.eventKey, K8sEventPatternMatcher.findFirstMatch(snapshot, req)));
        }
    }

    private static void validate(K8sEventPatternCreateDTO req) {
        boolean hasTypeCriterion = isNotBlank(req.typeRegex);
        boolean hasReasonCriterion = isNotBlank(req.reasonRegex);
        boolean hasMessageCriterion = isNotBlank(req.messageRegex);
        boolean hasKindCriterion = isNotBlank(req.involvedObjectKindRegex);
        boolean hasNameCriterion = isNotBlank(req.involvedObjectNameRegex);
        boolean hasLabelCriterion = isNotBlank(req.labelKeyRegex) || isNotBlank(req.labelValueRegex);
        if (!hasTypeCriterion && !hasReasonCriterion && !hasMessageCriterion
                && !hasKindCriterion && !hasNameCriterion && !hasLabelCriterion) {
            throw new IllegalArgumentException(
                    "At least one of typeRegex/reasonRegex/messageRegex/involvedObjectKindRegex/involvedObjectNameRegex/labelKeyRegex/labelValueRegex is required");
        }
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

    private K8sEventPatternDTO findById(String id) {
        return LsUtils.findFirst(patterns, p -> p.id.equals(id));
    }

    private void persist() {
        store.writeAll(patterns);
    }

}
