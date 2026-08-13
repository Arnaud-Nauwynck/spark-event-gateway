package fr.an.spark.gateway.dto.sqlpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/** The rule (if any) matching one {@code SqlExecutionMatchRequestDTO}, as resolved by {@code SqlExecutionPatternMatcher}. */
@NoArgsConstructor @AllArgsConstructor
public class SqlExecutionPatternMatchDTO {

    public long execId;

    /** null if no configured rule matched this SQL execution. */
    public SqlExecutionPatternDTO matchedPattern;

}
