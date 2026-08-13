package fr.an.spark.gateway.sqlpattern;

import fr.an.spark.gateway.clusters.SparkClustersService;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionMatchRequestDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionOccurrenceDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternCreateDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternMatchDTO;
import fr.an.spark.gateway.utils.LsUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * CRUD registry of user-defined {@link SqlExecutionPatternDTO}s, persisted as a single json file
 * (see {@link SqlExecutionPatternStore}). Patterns classify recurring SQL executions (primarily by
 * their resolved callSite short/long messages) with a user comment and "estimated" reference values,
 * to help spot regressions or unexpected new/missing SQL executions across app runs.
 */
@Service
public class SqlExecutionPatternService {

    private final SqlExecutionPatternStore store;
    private final SqlExecutionOccurrenceSearchService occurrenceSearchService;

    private final Object lock = new Object();

    // @GuardedBy("lock")
    private final List<SqlExecutionPatternDTO> patterns;

    @Autowired
    public SqlExecutionPatternService(SparkEventAppConfigurationProperties appProps, SparkClustersService clustersService) {
        this.store = new SqlExecutionPatternStore(new File(appProps.getSqlExecutionPatternFile()));
        this.patterns = new ArrayList<>(store.readAll());
        this.occurrenceSearchService = new SqlExecutionOccurrenceSearchService(clustersService);
    }

    public List<SqlExecutionPatternDTO> list() {
        synchronized (lock) {
            return new ArrayList<>(patterns);
        }
    }

    public SqlExecutionPatternDTO get(String id) {
        synchronized (lock) {
            var pattern = findById(id);
            if (pattern == null) {
                throw new IllegalArgumentException("No SqlExecutionPattern with id: " + id);
            }
            return pattern;
        }
    }

    public SqlExecutionPatternDTO create(SqlExecutionPatternCreateDTO req) {
        validate(req);
        synchronized (lock) {
            long now = System.currentTimeMillis();
            var pattern = new SqlExecutionPatternDTO(UUID.randomUUID().toString(),
                    req.name, req.comment, req.sparkAppNamePattern, req.callSiteShortRegex, req.callSiteLongRegex,
                    req.estimatedIndexInSparkApp, req.estimatedIsRepeated, req.estimatedCountPerDay,
                    req.estimatedMinDurationMillis, req.estimatedMaxDurationMillis, req.estimatedAvgDurationMillis,
                    req.estimatedMinShuffleReadBytes, req.estimatedMaxShuffleReadBytes, req.estimatedAvgShuffleReadBytes,
                    req.estimatedMinShuffleWriteBytes, req.estimatedMaxShuffleWriteBytes, req.estimatedAvgShuffleWriteBytes,
                    now, now);
            patterns.add(pattern);
            persist();
            return pattern;
        }
    }

    public SqlExecutionPatternDTO update(String id, SqlExecutionPatternCreateDTO req) {
        validate(req);
        synchronized (lock) {
            var pattern = findById(id);
            if (pattern == null) {
                throw new IllegalArgumentException("No SqlExecutionPattern with id: " + id);
            }
            pattern.name = req.name;
            pattern.comment = req.comment;
            pattern.sparkAppNamePattern = req.sparkAppNamePattern;
            pattern.callSiteShortRegex = req.callSiteShortRegex;
            pattern.callSiteLongRegex = req.callSiteLongRegex;
            pattern.estimatedIndexInSparkApp = req.estimatedIndexInSparkApp;
            pattern.estimatedIsRepeated = req.estimatedIsRepeated;
            pattern.estimatedCountPerDay = req.estimatedCountPerDay;
            pattern.estimatedMinDurationMillis = req.estimatedMinDurationMillis;
            pattern.estimatedMaxDurationMillis = req.estimatedMaxDurationMillis;
            pattern.estimatedAvgDurationMillis = req.estimatedAvgDurationMillis;
            pattern.estimatedMinShuffleReadBytes = req.estimatedMinShuffleReadBytes;
            pattern.estimatedMaxShuffleReadBytes = req.estimatedMaxShuffleReadBytes;
            pattern.estimatedAvgShuffleReadBytes = req.estimatedAvgShuffleReadBytes;
            pattern.estimatedMinShuffleWriteBytes = req.estimatedMinShuffleWriteBytes;
            pattern.estimatedMaxShuffleWriteBytes = req.estimatedMaxShuffleWriteBytes;
            pattern.estimatedAvgShuffleWriteBytes = req.estimatedAvgShuffleWriteBytes;
            pattern.updatedAtEpochMillis = System.currentTimeMillis();
            persist();
            return pattern;
        }
    }

    public void delete(String id) {
        synchronized (lock) {
            boolean removed = patterns.removeIf(p -> p.id.equals(id));
            if (!removed) {
                throw new IllegalArgumentException("No SqlExecutionPattern with id: " + id);
            }
            persist();
        }
    }

    /** Classifies each given SQL execution against all patterns (first match wins, in list order). */
    public List<SqlExecutionPatternMatchDTO> classify(List<SqlExecutionMatchRequestDTO> reqs) {
        synchronized (lock) {
            List<SqlExecutionPatternDTO> snapshot = new ArrayList<>(patterns);
            return LsUtils.map(reqs, req -> new SqlExecutionPatternMatchDTO(
                    req.execId, SqlExecutionPatternMatcher.findFirstMatch(snapshot, req)));
        }
    }

    /** Searches persisted day-partitioned app summaries in [fromDay,toDay] for occurrences matching this pattern. */
    public List<SqlExecutionOccurrenceDTO> searchOccurrences(String id, LocalDate fromDay, LocalDate toDay, String clusterNameFilter) {
        var pattern = get(id);
        return occurrenceSearchService.search(pattern, fromDay, toDay, clusterNameFilter);
    }

    private static void validate(SqlExecutionPatternCreateDTO req) {
        boolean hasAppNameCriterion = req.sparkAppNamePattern != null && !req.sparkAppNamePattern.isBlank();
        boolean hasShortCriterion = req.callSiteShortRegex != null && !req.callSiteShortRegex.isBlank();
        boolean hasLongCriterion = req.callSiteLongRegex != null && !req.callSiteLongRegex.isBlank();
        if (!hasAppNameCriterion && !hasShortCriterion && !hasLongCriterion) {
            throw new IllegalArgumentException("At least one of sparkAppNamePattern/callSiteShortRegex/callSiteLongRegex is required");
        }
    }

    private SqlExecutionPatternDTO findById(String id) {
        return LsUtils.findFirst(patterns, p -> p.id.equals(id));
    }

    private void persist() {
        store.writeAll(patterns);
    }

}
