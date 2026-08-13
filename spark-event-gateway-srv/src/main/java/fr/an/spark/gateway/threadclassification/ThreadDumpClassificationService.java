package fr.an.spark.gateway.threadclassification;

import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties;
import fr.an.spark.gateway.dto.executor.ThreadDumpDTO;
import fr.an.spark.gateway.dto.threadclassification.ThreadDumpClassificationCreateDTO;
import fr.an.spark.gateway.dto.threadclassification.ThreadDumpClassificationMatchDTO;
import fr.an.spark.gateway.dto.threadclassification.ThreadDumpClassificationRuleDTO;
import fr.an.spark.gateway.utils.LsUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * CRUD registry of user-defined {@link ThreadDumpClassificationRuleDTO}s, persisted as a single
 * json file (see {@link ThreadDumpClassificationStore}). Rules classify {@code ThreadDumpDTO}s
 * (ex: recurring idle pool workers, known blocking waits) by matching a thread-name regex and/or
 * a stack-trace regex, and are shown/applied wherever thread dumps are displayed.
 */
@Service
public class ThreadDumpClassificationService {

    private final ThreadDumpClassificationStore store;

    private final Object lock = new Object();

    // @GuardedBy("lock")
    private final List<ThreadDumpClassificationRuleDTO> rules;

    @Autowired
    public ThreadDumpClassificationService(SparkEventAppConfigurationProperties appProps) {
        this.store = new ThreadDumpClassificationStore(new File(appProps.getThreadDumpClassificationFile()));
        this.rules = new ArrayList<>(store.readAll());
    }

    public List<ThreadDumpClassificationRuleDTO> list() {
        synchronized (lock) {
            return new ArrayList<>(rules);
        }
    }

    public ThreadDumpClassificationRuleDTO get(String id) {
        synchronized (lock) {
            var rule = findById(id);
            if (rule == null) {
                throw new IllegalArgumentException("No ThreadDump classification rule with id: " + id);
            }
            return rule;
        }
    }

    public ThreadDumpClassificationRuleDTO create(ThreadDumpClassificationCreateDTO req) {
        validate(req);
        synchronized (lock) {
            long now = System.currentTimeMillis();
            var rule = new ThreadDumpClassificationRuleDTO(UUID.randomUUID().toString(),
                    req.name, req.threadNameRegex, req.stackTraceRegex, req.comment, req.idle, now, now);
            rules.add(rule);
            persist();
            return rule;
        }
    }

    public ThreadDumpClassificationRuleDTO update(String id, ThreadDumpClassificationCreateDTO req) {
        validate(req);
        synchronized (lock) {
            var rule = findById(id);
            if (rule == null) {
                throw new IllegalArgumentException("No ThreadDump classification rule with id: " + id);
            }
            rule.name = req.name;
            rule.threadNameRegex = req.threadNameRegex;
            rule.stackTraceRegex = req.stackTraceRegex;
            rule.comment = req.comment;
            rule.idle = req.idle;
            rule.updatedAtEpochMillis = System.currentTimeMillis();
            persist();
            return rule;
        }
    }

    public void delete(String id) {
        synchronized (lock) {
            boolean removed = rules.removeIf(r -> r.id.equals(id));
            if (!removed) {
                throw new IllegalArgumentException("No ThreadDump classification rule with id: " + id);
            }
            persist();
        }
    }

    /** Classifies each given thread dump against all rules (first match wins, in list order). */
    public List<ThreadDumpClassificationMatchDTO> classify(List<ThreadDumpDTO> threads) {
        synchronized (lock) {
            List<ThreadDumpClassificationRuleDTO> snapshot = new ArrayList<>(rules);
            return LsUtils.map(threads, t -> new ThreadDumpClassificationMatchDTO(
                    t.threadId, t.threadName, ThreadDumpClassifier.findFirstMatch(snapshot, t)));
        }
    }

    private static void validate(ThreadDumpClassificationCreateDTO req) {
        boolean hasThreadNameCriterion = req.threadNameRegex != null && !req.threadNameRegex.isBlank();
        boolean hasStackTraceCriterion = req.stackTraceRegex != null && !req.stackTraceRegex.isBlank();
        if (!hasThreadNameCriterion && !hasStackTraceCriterion) {
            throw new IllegalArgumentException("At least one of threadNameRegex/stackTraceRegex is required");
        }
    }

    private ThreadDumpClassificationRuleDTO findById(String id) {
        return LsUtils.findFirst(rules, r -> r.id.equals(id));
    }

    private void persist() {
        store.writeAll(rules);
    }

}
