package fr.an.spark.gateway.dto.threadclassification;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * User-defined rule matching {@code ThreadDumpDTO}s, to classify recurring/known threads (ex: idle
 * pool workers, known blocking waits) with a user comment and an "idle" flag.
 * </p>
 * A rule matches a thread dump when every configured (non-blank) criterion matches:
 * <ul>
 *   <li>{@link #threadNameRegex}, matched against the thread's {@code threadName};</li>
 *   <li>{@link #stackTraceRegex}, matched against the thread's stack trace, formatted one frame
 *       per line as {@code className.methodName(fileName:lineNumber)}.</li>
 * </ul>
 * At least one of the two must be set. Both are regular expressions searched with
 * {@link java.util.regex.Matcher#find()} (not required to match the whole string).
 */
@NoArgsConstructor @AllArgsConstructor
public class ThreadDumpClassificationRuleDTO {

    public String id;

    public String name;

    public String threadNameRegex;

    public String stackTraceRegex;

    public String comment;

    public boolean idle;

    public long createdAtEpochMillis;

    public long updatedAtEpochMillis;

}
