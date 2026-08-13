package fr.an.spark.gateway.clusters.k8s;

import fr.an.spark.gateway.clusters.k8s.crd.SparkApplicationSpec;
import lombok.Getter;

import java.util.Map;

/**
 * Dynamic allocation settings for a Spark-on-k8s app, resolved from the SparkApplication CRD's
 * {@code spec.dynamicAllocation} block and/or equivalent {@code spark.dynamicAllocation.*}
 * {@code spec.sparkConf} properties (spec.dynamicAllocation takes precedence when both are set).
 */
@Getter
public class K8sSparkDynamicAllocationInfo {

    private final boolean enabled;
    private final Integer initialExecutors;
    private final Integer minExecutors;
    private final Integer maxExecutors;
    private final boolean shuffleTrackingEnabled;
    private final String shuffleTrackingTimeout;

    private final Double executorAllocationRatio;
    private final String schedulerBacklogTimeout;
    private final String sustainedSchedulerBacklogTimeout;
    private final String executorIdleTimeout;
    private final String cachedExecutorIdleTimeout;

    public K8sSparkDynamicAllocationInfo(SparkApplicationSpec spec) {
        SparkApplicationSpec.DynamicAllocation da = (spec != null) ? spec.getDynamicAllocation() : null;
        Map<String, String> conf = (spec != null && spec.getSparkConf() != null) ? spec.getSparkConf() : Map.of();

        this.enabled = (da != null && da.getEnabled() != null)
                ? da.getEnabled()
                : parseBoolean(conf.get("spark.dynamicAllocation.enabled"), false);
        this.initialExecutors = (da != null && da.getInitialExecutors() != null)
                ? da.getInitialExecutors()
                : parseInteger(conf.get("spark.dynamicAllocation.initialExecutors"));
        this.minExecutors = (da != null && da.getMinExecutors() != null)
                ? da.getMinExecutors()
                : parseInteger(conf.get("spark.dynamicAllocation.minExecutors"));
        this.maxExecutors = (da != null && da.getMaxExecutors() != null)
                ? da.getMaxExecutors()
                : parseInteger(conf.get("spark.dynamicAllocation.maxExecutors"));
        this.shuffleTrackingEnabled = (da != null && da.getShuffleTrackingEnabled() != null)
                ? da.getShuffleTrackingEnabled()
                : parseBoolean(conf.get("spark.dynamicAllocation.shuffleTracking.enabled"), false);
        this.shuffleTrackingTimeout = (da != null && da.getShuffleTrackingTimeout() != null)
                ? da.getShuffleTrackingTimeout()
                : conf.get("spark.dynamicAllocation.shuffleTracking.timeout");

        this.executorAllocationRatio = parseDouble(conf.get("spark.dynamicAllocation.executorAllocationRatio"));
        this.schedulerBacklogTimeout = conf.get("spark.dynamicAllocation.schedulerBacklogTimeout");
        this.sustainedSchedulerBacklogTimeout = conf.get("spark.dynamicAllocation.sustainedSchedulerBacklogTimeout");
        this.executorIdleTimeout = conf.get("spark.dynamicAllocation.executorIdleTimeout");
        this.cachedExecutorIdleTimeout = conf.get("spark.dynamicAllocation.cachedExecutorIdleTimeout");
    }

    private static boolean parseBoolean(String value, boolean defaultValue) {
        return (value != null) ? Boolean.parseBoolean(value) : defaultValue;
    }

    private static Integer parseInteger(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Double parseDouble(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Double.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

}
