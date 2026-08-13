package fr.an.spark.gateway.sqlpattern;

import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionMatchRequestDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternDTO;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Stateless matching of {@link SqlExecutionPatternDTO}s against {@link SqlExecutionMatchRequestDTO}s. */
public class SqlExecutionPatternMatcher {

    private SqlExecutionPatternMatcher() {
    }

    /** First rule (in list order) matching {@code req}, or null if none do. */
    public static SqlExecutionPatternDTO findFirstMatch(List<SqlExecutionPatternDTO> patterns, SqlExecutionMatchRequestDTO req) {
        for (var pattern : patterns) {
            if (matches(pattern, req)) {
                return pattern;
            }
        }
        return null;
    }

    public static boolean matches(SqlExecutionPatternDTO pattern, SqlExecutionMatchRequestDTO req) {
        boolean hasAppNameCriterion = isNotBlank(pattern.sparkAppNamePattern);
        boolean hasShortCriterion = isNotBlank(pattern.callSiteShortRegex);
        boolean hasLongCriterion = isNotBlank(pattern.callSiteLongRegex);
        if (!hasAppNameCriterion && !hasShortCriterion && !hasLongCriterion) {
            return false; // rule with no criteria configured never matches
        }
        if (hasAppNameCriterion && !safeFind(pattern.sparkAppNamePattern, req.sparkAppName)) {
            return false;
        }
        if (hasShortCriterion && !safeFind(pattern.callSiteShortRegex, req.callSiteShortMessage)) {
            return false;
        }
        if (hasLongCriterion && !safeFind(pattern.callSiteLongRegex, req.callSiteLongMessage)) {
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

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

}
