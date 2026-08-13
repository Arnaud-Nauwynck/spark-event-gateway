package fr.an.spark.gateway.dto.sqlpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * User-defined rule matching recurring {@code SparkSQLExecutionEventSummaryDTO}s (primarily by their
 * resolved callSite short/long messages), to attach a user comment and "estimated" reference values
 * (expected position/frequency/duration/shuffle volume) - useful to spot regressions or unexpected
 * new/missing SQL executions across app runs.
 * </p>
 * A rule matches when every configured (non-blank) criterion matches:
 * <ul>
 *   <li>{@link #sparkAppNamePattern}, matched against the app's name;</li>
 *   <li>{@link #callSiteShortRegex}, matched against the resolved callSite short message;</li>
 *   <li>{@link #callSiteLongRegex}, matched against the resolved callSite long message.</li>
 * </ul>
 * At least one of the three must be set. All are regular expressions searched with
 * {@link java.util.regex.Matcher#find()} (not required to match the whole string).
 */
@NoArgsConstructor @AllArgsConstructor
public class SqlExecutionPatternDTO {

    public String id;

    public String name;

    public String comment;

    public String sparkAppNamePattern;

    public String callSiteShortRegex;

    public String callSiteLongRegex;

    /** expected 0-based position of this SQL execution among its app's SQL executions, if known/stable. */
    public Integer estimatedIndexInSparkApp;

    /** whether this SQL execution is expected to run repeatedly (ex: once per partition/batch) rather than once per app. */
    public Boolean estimatedIsRepeated;

    public Double estimatedCountPerDay;

    public Long estimatedMinDurationMillis;
    public Long estimatedMaxDurationMillis;
    public Long estimatedAvgDurationMillis;

    public Long estimatedMinShuffleReadBytes;
    public Long estimatedMaxShuffleReadBytes;
    public Long estimatedAvgShuffleReadBytes;

    public Long estimatedMinShuffleWriteBytes;
    public Long estimatedMaxShuffleWriteBytes;
    public Long estimatedAvgShuffleWriteBytes;

    public long createdAtEpochMillis;

    public long updatedAtEpochMillis;

}
