package fr.an.spark.gateway.clusters.k8s;

import fr.an.spark.gateway.clusters.k8s.crd.SparkApplicationSpec;
import lombok.Getter;

import java.util.Map;

/**
 * Driver/executor cpu+memory requests for a Spark-on-k8s app, resolved from the SparkApplication
 * CRD's {@code spec.sparkConf} (ex: "spark.driver.memory", "spark.kubernetes.driver.request.cores",
 * "spark.executor.cores", "spark.kubernetes.executor.limit.cores", ...).
 *
 * <p>Note "spark.driver.cores"/"spark.executor.cores" (JVM-level task parallelism, whole cores,
 * default 1) and "spark.kubernetes.*.request.cores" (the k8s pod's cpu request, a Quantity - ex:
 * "100m") are independent settings, not fallbacks of one another: it's typical for a driver/executor
 * to request e.g. 100m of cpu from k8s while still running with spark.*.cores=1 worth of task slots.
 */
@Getter
public class K8sSparkResourceRequestsInfo {

    private final String driverMemory;
    private final String driverMemoryOverhead;
    /** "spark.driver.cores": JVM-level task parallelism (whole cores), default 1. */
    private final Integer driverCores;
    /** "spark.kubernetes.driver.request.cores": k8s pod cpu request, as a Quantity string (ex: "100m"). */
    private final String driverCoresRequest;
    /** "spark.kubernetes.driver.request.cores" parsed to millicpu (ex: "100m" -> 100, "1" -> 1000). */
    private final Integer driverCoresRequestMillis;
    /** "spark.kubernetes.driver.limit.cores". */
    private final String driverCoresLimit;

    private final String executorMemory;
    private final String executorMemoryOverhead;
    /** "spark.executor.cores": JVM-level task parallelism (whole cores), default 1. */
    private final Integer executorCores;
    /** "spark.kubernetes.executor.request.cores": k8s pod cpu request, as a Quantity string (ex: "100m"). */
    private final String executorCoresRequest;
    /** "spark.kubernetes.executor.request.cores" parsed to millicpu (ex: "100m" -> 100, "1" -> 1000). */
    private final Integer executorCoresRequestMillis;
    /** "spark.kubernetes.executor.limit.cores". */
    private final String executorCoresLimit;
    private final Integer executorInstances;

    public K8sSparkResourceRequestsInfo(SparkApplicationSpec spec) {
        Map<String, String> conf = (spec != null && spec.getSparkConf() != null) ? spec.getSparkConf() : Map.of();

        this.driverMemory = conf.get("spark.driver.memory");
        this.driverMemoryOverhead = firstNonNull(conf,
                "spark.kubernetes.driver.memoryOverhead", "spark.driver.memoryOverhead");
        this.driverCores = parseInteger(conf.get("spark.driver.cores"));
        this.driverCoresRequest = conf.get("spark.kubernetes.driver.request.cores");
        this.driverCoresRequestMillis = parseCpuMillis(this.driverCoresRequest);
        this.driverCoresLimit = conf.get("spark.kubernetes.driver.limit.cores");

        this.executorMemory = conf.get("spark.executor.memory");
        this.executorMemoryOverhead = firstNonNull(conf,
                "spark.kubernetes.executor.memoryOverhead", "spark.executor.memoryOverhead");
        this.executorCores = parseInteger(conf.get("spark.executor.cores"));
        this.executorCoresRequest = conf.get("spark.kubernetes.executor.request.cores");
        this.executorCoresRequestMillis = parseCpuMillis(this.executorCoresRequest);
        this.executorCoresLimit = conf.get("spark.kubernetes.executor.limit.cores");
        this.executorInstances = parseInteger(conf.get("spark.executor.instances"));
    }

    private static String firstNonNull(Map<String, String> conf, String... keys) {
        for (String key : keys) {
            String value = conf.get(key);
            if (value != null) {
                return value;
            }
        }
        return null;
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

    /** Parses a k8s cpu Quantity (ex: "100m", "0.5", "1") to millicpu. Returns null if unparseable. */
    private static Integer parseCpuMillis(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        try {
            if (trimmed.endsWith("m")) {
                return Integer.valueOf(trimmed.substring(0, trimmed.length() - 1).trim());
            }
            return (int) Math.round(Double.parseDouble(trimmed) * 1000.0);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

}
