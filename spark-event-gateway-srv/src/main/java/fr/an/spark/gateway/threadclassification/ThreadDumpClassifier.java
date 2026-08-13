package fr.an.spark.gateway.threadclassification;

import fr.an.spark.gateway.dto.executor.ThreadDumpDTO;
import fr.an.spark.gateway.dto.executor.ThreadMethodDTO;
import fr.an.spark.gateway.dto.threadclassification.ThreadDumpClassificationRuleDTO;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Stateless matching of {@link ThreadDumpClassificationRuleDTO}s against {@link ThreadDumpDTO}s. */
public class ThreadDumpClassifier {

    private ThreadDumpClassifier() {
    }

    /** First rule (in list order) matching {@code thread}, or null if none do. */
    public static ThreadDumpClassificationRuleDTO findFirstMatch(List<ThreadDumpClassificationRuleDTO> rules, ThreadDumpDTO thread) {
        for (var rule : rules) {
            if (matches(rule, thread)) {
                return rule;
            }
        }
        return null;
    }

    public static boolean matches(ThreadDumpClassificationRuleDTO rule, ThreadDumpDTO thread) {
        boolean hasThreadNameCriterion = isNotBlank(rule.threadNameRegex);
        boolean hasStackTraceCriterion = isNotBlank(rule.stackTraceRegex);
        if (!hasThreadNameCriterion && !hasStackTraceCriterion) {
            return false; // rule with no criteria configured never matches
        }
        if (hasThreadNameCriterion && !safeFind(rule.threadNameRegex, thread.threadName)) {
            return false;
        }
        if (hasStackTraceCriterion && !safeFind(rule.stackTraceRegex, formatStackTrace(thread))) {
            return false;
        }
        return true;
    }

    private static boolean safeFind(String regex, String text) {
        if (text == null) {
            return false;
        }
        try {
            return Pattern.compile(regex).matcher(text).find();
        } catch (PatternSyntaxException ex) {
            return false; // invalid regex: never matches, rather than failing the whole request
        }
    }

    /** one stack frame per line, as {@code className.methodName(fileName:lineNumber)} - same format used across the thread-dump UI. */
    public static String formatStackTrace(ThreadDumpDTO thread) {
        if (thread.stackTrace == null || thread.stackTrace.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (ThreadMethodDTO f : thread.stackTrace) {
            sb.append(f.className != null ? f.className : "?")
                    .append('.')
                    .append(f.methodName != null ? f.methodName : "?");
            if (f.fileName != null) {
                sb.append('(').append(f.fileName);
                if (f.lineNumber > 0) {
                    sb.append(':').append(f.lineNumber);
                }
                sb.append(')');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

}
