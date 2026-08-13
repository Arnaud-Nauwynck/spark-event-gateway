package fr.an.spark.gateway.dto.sqlpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/** One SQL execution to classify against persisted {@link SqlExecutionPatternDTO}s - a lightweight probe, not the full SQL exec summary. */
@NoArgsConstructor @AllArgsConstructor
public class SqlExecutionMatchRequestDTO {

    /** caller-supplied correlation key (ex: execId), echoed back unchanged in the match result. */
    public long execId;

    public String sparkAppName;

    public String callSiteShortMessage;

    public String callSiteLongMessage;

}
