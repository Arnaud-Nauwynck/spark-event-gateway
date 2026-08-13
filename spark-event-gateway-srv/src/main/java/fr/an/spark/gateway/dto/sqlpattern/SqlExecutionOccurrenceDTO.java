package fr.an.spark.gateway.dto.sqlpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * One SQL execution found to match a {@link SqlExecutionPatternDTO}, while searching persisted
 * day-partitioned app summaries over a date range (see {@code SqlExecutionPatternOccurrenceSearchService}).
 * </p>
 * Only executions retained in a day's persisted summary are searched (its top-N longest, and top-N
 * per repeated callSite) - executions that didn't make either top-N cut are not found.
 */
@NoArgsConstructor @AllArgsConstructor
public class SqlExecutionOccurrenceDTO {

    public String clusterName;

    public String sparkAppName;

    /** yyyy-MM-dd day this occurrence's app summary was persisted under. */
    public String day;

    public long execId;

    public long startTime;

    public int durationMillis;

    public String callSiteShortMessage;

    public String callSiteLongMessage;

    /** best-effort, summed from plan.metrics entries whose name looks like a shuffle-read byte metric; 0 if not available. */
    public long shuffleReadBytes;

    /** best-effort, summed from plan.metrics entries whose name looks like a shuffle-write byte metric; 0 if not available. */
    public long shuffleWriteBytes;

    public String endErrorMessage;

}
