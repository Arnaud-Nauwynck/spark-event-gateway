package fr.an.spark.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Data
@Component @ConfigurationProperties(prefix="app")
public class SparkEventAppConfigurationProperties {

    protected List<SparkClusterConfProperties> sparkClusters;

    /** local dir where FlameGraphTrackerService persists one json file per flame graph. */
    protected String flameGraphOutputDir = "./data/flamegraphs";

    /** local json file where user-defined ThreadDump classification rules are persisted. */
    protected String threadDumpClassificationFile = "./data/thread-dump-classifications.json";

    /** local json file where user-defined SqlExecutionPattern rules are persisted. */
    protected String sqlExecutionPatternFile = "./data/sql-execution-patterns.json";

    /** local json file where user-defined K8sEventPattern rules are persisted. */
    protected String k8sEventPatternFile = "./data/k8s-event-patterns.json";

    public enum SparkClusterType {
        SparkEventLogDir_Local,
        SparkEventLogDir_K8s
    }

    @Data
    public static class SparkClusterConfProperties {
        protected String name;
        protected SparkClusterType type;
        protected String sourceLocalDir;
        protected String destSummaryLocalDir;

        // for type=SparkEventLogDir_K8s
        protected String k8sNamespace;
        protected String k8sContext;
        protected String eventLogDirUri;

        // writable dir for persisted per-app summary JSON files, day-partitioned:
        // $summaryOutputDirUri/$clusterName/$yyyy-MM-dd/$sparkApplicationId.json
        // (same URI schemes as eventLogDirUri: local path, hdfs://, s3a://, abfs(s)://)
        protected String summaryOutputDirUri;

        // for eventLogDirUri scheme abfs:// / abfss:// (Azure Data Lake Storage Gen2)
        protected String adlsAccountUrl;
        protected String adlsFileSystemName;
    }

}
