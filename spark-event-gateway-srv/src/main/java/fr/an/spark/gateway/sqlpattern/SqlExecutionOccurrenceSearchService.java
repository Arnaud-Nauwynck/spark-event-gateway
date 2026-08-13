package fr.an.spark.gateway.sqlpattern;

import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClustersService;
import fr.an.spark.gateway.dto.eventSummary.SparkAppSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO.SparkPlanInfoSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO.SparkPlanInfoSummaryDTO.MetricValueHolderSummary;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO.SparkSQLExecutionEventSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.TemplateStringEntryDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionMatchRequestDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionOccurrenceDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternDTO;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Searches persisted day-partitioned app summaries (see {@code SparkCluster.listPastDayApps}) over a
 * date range for {@code SparkSQLExecutionEventSummaryDTO}s matching a {@link SqlExecutionPatternDTO}.
 * </p>
 * Only searches each day's already-persisted top-N summaries ({@code longestSqlExecs} and
 * {@code repeatedLongestSqlExecsPerCallSites}' top execs) - SQL executions that didn't make either
 * top-N cut for their day are not found. Does not read/replay raw event logs.
 */
@Slf4j
public class SqlExecutionOccurrenceSearchService {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final SparkClustersService clustersService;

    public SqlExecutionOccurrenceSearchService(SparkClustersService clustersService) {
        this.clustersService = clustersService;
    }

    public List<SqlExecutionOccurrenceDTO> search(SqlExecutionPatternDTO pattern, LocalDate fromDay, LocalDate toDay, String clusterNameFilter) {
        List<SparkCluster> clusters = (clusterNameFilter != null && !clusterNameFilter.isBlank())
                ? List.of(clustersService.getCluster(clusterNameFilter))
                : clustersService.listClusters();

        List<SqlExecutionOccurrenceDTO> res = new ArrayList<>();
        for (var cluster : clusters) {
            for (LocalDate day = fromDay; !day.isAfter(toDay); day = day.plusDays(1)) {
                List<SparkAppSummaryDTO> appSummaries;
                try {
                    appSummaries = cluster.listPastDayApps(day);
                } catch (Exception ex) {
                    log.warn("Failed to list apps for cluster {} day {}: {}", cluster.clusterName, day, ex.getMessage());
                    continue;
                }
                for (var appSummary : appSummaries) {
                    res.addAll(searchWithinApp(cluster.clusterName, appSummary, day, pattern));
                }
            }
        }
        return res;
    }

    private List<SqlExecutionOccurrenceDTO> searchWithinApp(String clusterName, SparkAppSummaryDTO appSummary, LocalDate day, SqlExecutionPatternDTO pattern) {
        Map<Integer, String> callSiteShortById = toTextById(appSummary.templateDictionariesEntries != null ? appSummary.templateDictionariesEntries.callSiteShortEntries : null);
        Map<Integer, String> callSiteLongById = toTextById(appSummary.templateDictionariesEntries != null ? appSummary.templateDictionariesEntries.callSiteLongEntries : null);

        // dedupe by execId: the same SQL exec can appear in both longestSqlExecs and a repeated-callSite group
        Map<Long, SparkSQLExecutionEventSummaryDTO> candidatesByExecId = new LinkedHashMap<>();
        if (appSummary.longestSqlExecs != null) {
            for (var e : appSummary.longestSqlExecs) {
                candidatesByExecId.put(e.execId, e);
            }
        }
        if (appSummary.repeatedLongestSqlExecsPerCallSites != null) {
            for (var group : appSummary.repeatedLongestSqlExecsPerCallSites) {
                if (group.topSqlExecs == null) continue;
                for (var e : group.topSqlExecs) {
                    candidatesByExecId.putIfAbsent(e.execId, e);
                }
            }
        }

        List<SqlExecutionOccurrenceDTO> res = new ArrayList<>();
        for (var sqlExec : candidatesByExecId.values()) {
            String shortMessage = sqlExec.callSiteTemplated != null ? callSiteShortById.get(sqlExec.callSiteTemplated.shortTemplateId) : null;
            String longMessage = sqlExec.callSiteTemplated != null ? callSiteLongById.get(sqlExec.callSiteTemplated.longTemplateId) : null;

            var matchReq = new SqlExecutionMatchRequestDTO(sqlExec.execId, appSummary.sparkAppName, shortMessage, longMessage);
            if (!SqlExecutionPatternMatcher.matches(pattern, matchReq)) {
                continue;
            }

            long[] shuffleBytes = extractShuffleBytes(sqlExec.plan);
            res.add(new SqlExecutionOccurrenceDTO(clusterName, appSummary.sparkAppName, DAY_FORMAT.format(day),
                    sqlExec.execId, sqlExec.startTime, sqlExec.duration, shortMessage, longMessage,
                    shuffleBytes[0], shuffleBytes[1], sqlExec.endErrorMessage));
        }
        return res;
    }

    private static Map<Integer, String> toTextById(List<TemplateStringEntryDTO> entries) {
        Map<Integer, String> res = new HashMap<>();
        if (entries != null) {
            for (var entry : entries) {
                res.put(entry.id, entry.text);
            }
        }
        return res;
    }

    /** best-effort {shuffleReadBytes, shuffleWriteBytes}, summed over plan nodes whose metric name looks like a shuffle byte metric. */
    private static long[] extractShuffleBytes(SparkPlanInfoSummaryDTO plan) {
        long[] res = new long[]{0L, 0L};
        accumulateShuffleBytes(plan, res);
        return res;
    }

    private static void accumulateShuffleBytes(SparkPlanInfoSummaryDTO node, long[] acc) {
        if (node == null) {
            return;
        }
        if (node.metrics != null) {
            for (MetricValueHolderSummary m : node.metrics) {
                if (m.name == null) continue;
                String name = m.name.toLowerCase();
                if (!name.contains("shuffle") || !name.contains("byte")) {
                    continue;
                }
                if (name.contains("read")) {
                    acc[0] += m.lastValue;
                } else if (name.contains("written") || name.contains("write")) {
                    acc[1] += m.lastValue;
                }
            }
        }
        if (node.children != null) {
            for (var child : node.children) {
                accumulateShuffleBytes(child, acc);
            }
        }
    }

}
