package fr.an.spark.gateway.dto.threadclassification;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/** The rule (if any) matching one {@code ThreadDumpDTO}, as resolved by {@code ThreadDumpClassifier}. */
@NoArgsConstructor @AllArgsConstructor
public class ThreadDumpClassificationMatchDTO {

    public long threadId;

    public String threadName;

    /** null if no configured rule matched this thread. */
    public ThreadDumpClassificationRuleDTO matchedRule;

}
