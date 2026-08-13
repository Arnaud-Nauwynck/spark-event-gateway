package fr.an.spark.gateway.dto.k8seventpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * User-defined rule matching recurring k8s {@code Event}s (ex: FailedScheduling, OOMKilled, ImagePullBackOff),
 * to attach a user comment/category/severity and flag whether matching events can be ignored.
 * </p>
 * A rule matches when every configured (non-blank) criterion matches:
 * <ul>
 *   <li>{@link #typeRegex}, matched against the event type ("Normal"/"Warning");</li>
 *   <li>{@link #reasonRegex}, matched against the event reason;</li>
 *   <li>{@link #messageRegex}, matched against the event message;</li>
 *   <li>{@link #involvedObjectKindRegex}, matched against the involved object's kind (ex: "Pod");</li>
 *   <li>{@link #involvedObjectNameRegex}, matched against the involved object's name;</li>
 *   <li>{@link #labelKeyRegex} / {@link #labelValueRegex}, matched against the event's own metadata labels
 *   (at least one label must have its key match labelKeyRegex (if set) and its value match labelValueRegex (if set)).</li>
 * </ul>
 * At least one criterion must be set. All are regular expressions searched with
 * {@link java.util.regex.Matcher#find()} (not required to match the whole string).
 */
@NoArgsConstructor @AllArgsConstructor
public class K8sEventPatternDTO {

    public String id;

    public String name;

    public String typeRegex;

    public String reasonRegex;

    public String messageRegex;

    public String involvedObjectKindRegex;

    public String involvedObjectNameRegex;

    public String labelKeyRegex;

    public String labelValueRegex;

    /** free-text user comment/note about this pattern. */
    public String userComment;

    /** user-defined free-text category/grouping for matching events (ex: "infra", "oom", "scheduling"). */
    public String userCategory;

    /** user-defined severity for matching events (ex: "info", "warning", "critical"). */
    public String userSeverity;

    /** whether matching events can be ignored (ex: filtered out of alerting/UI by default). */
    public boolean canIgnoreEvent;

    public long createdAtEpochMillis;

    public long updatedAtEpochMillis;

}
