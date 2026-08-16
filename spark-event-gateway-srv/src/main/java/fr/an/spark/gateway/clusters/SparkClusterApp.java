package fr.an.spark.gateway.clusters;

import fr.an.spark.gateway.dto.clusters.SqlExecutionEventsDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkAppCommentCreateDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkAppCommentDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkAppSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO.SparkSQLExecutionEventSummaryDTO;
import fr.an.spark.gateway.dto.sql.NodeDuplicatesWithinSqlExecAnalysisDTO;
import fr.an.spark.gateway.eventlog.model.SparkEvent;
import fr.an.spark.gateway.service.SparkEventsUtil;
import fr.an.spark.gateway.sql.SparkPlanTree;
import fr.an.spark.gateway.sql.analysis.NodeDuplicatesExecAnalyser;
import fr.an.spark.gateway.utils.LsUtils;
import lombok.val;

import java.util.*;
import java.util.function.Predicate;

/**
 *
 */
public abstract class SparkClusterApp {

    public final SparkCluster cluster;
    public final SparkClusterAppKey appKey;

    public final String clusterName;
    public final String appName;

    protected SparkAppSummaryDTO cachedAppSummary;

    protected Map<Long,NodeDuplicatesWithinSqlExecAnalysisDTO> cachedNodeDuplicatesAnalysis = new HashMap<>();

    protected EventLogTrackerReader eventLogTrackerReader;


    // -----------------------------------------------------------------------------------------------------------------

    public SparkClusterApp(SparkCluster cluster, SparkClusterAppKey appKey) {
        this.cluster = Objects.requireNonNull(cluster);
        this.appKey = Objects.requireNonNull(appKey);
        this.clusterName = appKey.clusterName;
        this.appName = appKey.appName;
    }

    // -----------------------------------------------------------------------------------------------------------------

    public abstract Iterator<SparkEvent> getSparkEventsIterator();

    public SparkAppSummaryDTO toAppSummaryDTO() {
        if (cachedAppSummary == null) {
            cachedAppSummary = buildAppSummaryDTO();
        }
        return cachedAppSummary;
    }

    protected abstract SparkAppSummaryDTO buildAppSummaryDTO();

    /** Updates the in-memory cached summary in place (ex: after an incremental poll read new events). */
    protected synchronized void updateCachedAppSummary(SparkAppSummaryDTO updated) {
        this.cachedAppSummary = updated;
    }

    /** (Re)persists the given summary (including its {@code comments}) to this app's summary store. */
    protected abstract void persistAppSummary(SparkAppSummaryDTO summary);

    public List<SparkAppCommentDTO> listComments() {
        return toAppSummaryDTO().comments;
    }

    public synchronized SparkAppCommentDTO addComment(SparkAppCommentCreateDTO req) {
        var summary = toAppSummaryDTO();
        var now = System.currentTimeMillis();
        var comment = new SparkAppCommentDTO(UUID.randomUUID().toString(),
                req.text, req.category, req.severity, req.author, now, now);
        if (summary.comments == null) {
            summary.comments = new ArrayList<>();
        }
        summary.comments.add(comment);
        persistAppSummary(summary);
        return comment;
    }

    public synchronized SparkAppCommentDTO updateComment(String commentId, SparkAppCommentCreateDTO req) {
        var summary = toAppSummaryDTO();
        var existing = summary.comments != null ? LsUtils.findFirst(summary.comments, c -> c.id.equals(commentId)) : null;
        if (existing == null) {
            throw new IllegalArgumentException("No comment with id: " + commentId + " for app " + appKey);
        }
        existing.text = req.text;
        existing.category = req.category;
        existing.severity = req.severity;
        existing.author = req.author;
        existing.updatedAtEpochMillis = System.currentTimeMillis();
        persistAppSummary(summary);
        return existing;
    }

    public synchronized void deleteComment(String commentId) {
        var summary = toAppSummaryDTO();
        if (summary.comments != null) {
            summary.comments.removeIf(c -> c.id.equals(commentId));
        }
        persistAppSummary(summary);
    }

    public abstract List<SparkEventSummaryDTO> listSparkEventSummaryDTOs(int from, int limit);

    public List<SparkEventSummaryDTO> listSparkEventSummaryDTOs(Predicate<SparkEventSummaryDTO> pred) {
        // TODO not efficient!!!
        List<SparkEventSummaryDTO> tmpAllEventSummaries = listSparkEventSummaryDTOs(0, Integer.MAX_VALUE);
        return LsUtils.filter(tmpAllEventSummaries, pred);
    }

    public List<SparkSQLExecutionEventSummaryDTO> listSparkSqlExecutionEventDTOs() {
        // TODO not efficient!!!
        List<SparkEventSummaryDTO> tmpAllEventSummaries = listSparkEventSummaryDTOs(0, Integer.MAX_VALUE);
        return LsUtils.filterMap(tmpAllEventSummaries,
                e -> e instanceof SparkSQLExecutionEventSummaryDTO,
                e -> (SparkSQLExecutionEventSummaryDTO) e);
    }

    public SparkSQLExecutionEventSummaryDTO getSqlExecSummaryEvent(long sqlId) {
        // TODO not efficient!!!
        var tmpAllSql =  listSparkSqlExecutionEventDTOs();
        return LsUtils.findFirst(tmpAllSql, sqlExec -> sqlExec.execId == sqlId);
    }


    public SqlExecutionEventsDTO getSqlExecutionEvents(long sqlId) {
        Iterator<SparkEvent> eventsIter = getSparkEventsIterator();
        return SparkEventsUtil.eventsIterToSqlExecutionEventsDTO(eventsIter, sqlId);
    }

    public NodeDuplicatesWithinSqlExecAnalysisDTO analyseNodeDuplicatesWithinSqlExec(long sqlId) {
        NodeDuplicatesWithinSqlExecAnalysisDTO res = cachedNodeDuplicatesAnalysis.get(sqlId);
        if (null == res) {
            res = doAnalyseNodeDuplicatesWithinSqlExec(sqlId);
            cachedNodeDuplicatesAnalysis.put(sqlId, res);
        }
        return res;
    }

    private NodeDuplicatesWithinSqlExecAnalysisDTO doAnalyseNodeDuplicatesWithinSqlExec(long sqlId) {
        // internally use getSqlExecutionEvents + rebuild SqlExecTracer !
        Iterator<SparkEvent> eventsIter = getSparkEventsIterator();
        // *** Slow ***
        var sqlTracker = SparkEventsUtil.replayEventsIter_ForSqlExec(eventsIter, sqlId);
        SparkPlanTree planTree = sqlTracker.getCurrPlanInfoTree();
        return NodeDuplicatesExecAnalyser.analyseNodeDuplicatesWithinSqlExec(planTree);
    }

}
