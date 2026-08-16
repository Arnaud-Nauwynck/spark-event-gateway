package fr.an.spark.gateway.dto.eventSummary;

import fr.an.spark.gateway.dto.clusters.K8sPodEventSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO.*;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

@NoArgsConstructor @AllArgsConstructor
public class SparkAppSummaryDTO {

    public String clusterName;
    public String sparkAppName;

    public SparkApplicationConfigDTO sparkAppConfig;

    public SparkAppMetricsDTO appMetrics;

    public List<ExecutorSummaryDTO> executorSummaries;

    /** name of the last event log file read from, so a poll/restart can resume from here instead of re-scanning from file 1. */
    public String lastReadFileName;

    /** byte length of lastReadFileName as of the last successful read; unread bytes beyond this are new content to poll. */
    public long lastReadFileLength;

    /** epoch millis this summary was last (re-)persisted to disk. */
    public long lastSaveTimeMillis;

    // TODO @Deprecated..
    public SparkApplicationStartEventSummaryDTO applicationStart;
    public SparkApplicationEndEventSummaryDTO applicationEnd;
    public SparkLogStartEventSummaryDTO logStart;
    public SparkResourceProfileAddedEventSummaryDTO resourceProfileAdded;
    public SparkEnvironmentUpdateEventSummaryDTO envUpdate;

    /** top N longest durations SQLExecutions */
    public List<SparkSQLExecutionEventSummaryDTO> longestSqlExecs;

    /** top N longest durations TopLevel Job Execution */
    public List<SparkTopLevelJobExecEventSummaryDTO> longestTopLevelJobExecs;


    public List<RepeatedLongestSqlExecsPerCallSiteDTO> repeatedLongestSqlExecsPerCallSites;

    public List<RepeatedLongestTopLevelJobExecsPerCallSiteDTO> repeatedLongestTopLevelJobExecsPerCallSites;

    public TemplateDictionariesEntriesDTO templateDictionariesEntries;

    /** recent k8s Events referencing this app's driver/executor pods, if running on a K8sSparkCluster. */
    public List<K8sPodEventSummaryDTO> recentPodEvents;

    /** user-defined comments attached to this app, persisted alongside the rest of this summary. */
    public List<SparkAppCommentDTO> comments;

    @NoArgsConstructor @AllArgsConstructor
    public static class RepeatedLongestSqlExecsPerCallSiteDTO {
        public CallSiteTemplatedStringDTO callSite;
        public int count;
        public int durationSum;
        // TODO TaskMetricsDTO metricsSum;
        public List<SparkSQLExecutionEventSummaryDTO> topSqlExecs;
    }

    @NoArgsConstructor @AllArgsConstructor
    public static class RepeatedLongestTopLevelJobExecsPerCallSiteDTO {
        public CallSiteTemplatedStringDTO callSite;
        public int count;
        public int durationSum;
        // TODO TaskMetricsDTO metricsSum;
        public List<SparkTopLevelJobExecEventSummaryDTO> topJobsExecs;
    }

}
