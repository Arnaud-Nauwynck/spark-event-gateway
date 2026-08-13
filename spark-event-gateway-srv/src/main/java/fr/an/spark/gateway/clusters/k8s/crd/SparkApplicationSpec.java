package fr.an.spark.gateway.clusters.k8s.crd;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.google.common.base.Defaults;
import io.fabric8.kubernetes.api.model.KubernetesResource;
import lombok.Data;

import javax.annotation.meta.When;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SparkApplication.spec CRD for spark-on-k8s-operator
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SparkApplicationSpec implements KubernetesResource {

    protected String type; // "Java","Scala","Python","R"
    protected String mode; // "cluster","client"

    protected String image;

    protected String mainApplicationFile;

    protected String mainClass;

    protected List<String> args;

    /** freeform spark.* properties, ex: "spark.kubernetes.driver.request.cores", "spark.executor.memory", ... */
    protected Map<String, String> sparkConf;

    /** freeform hadoop properties */
    protected Map<String, String> hadoopConf;

    protected DynamicAllocation dynamicAllocation;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DynamicAllocation implements KubernetesResource {

        protected Boolean enabled;

        /**
         * default: spark.dynamicAllocation.minExecutors
         * Initial number of executors to run if dynamic allocation is enabled.
         */
        protected Integer initialExecutors;

        protected Integer minExecutors;

        protected Integer maxExecutors;

        /**
         * default: true
         * Enables shuffle file tracking for executors, which allows dynamic allocation without the need for an external shuffle service. This option will try to keep alive executors that are storing shuffle data for active jobs.	3.0.0
         */
        protected Boolean shuffleTrackingEnabled;

        /**
         * default: infinity
         * When shuffle tracking is enabled, controls the timeout for executors that are holding shuffle data. The default value means that Spark will rely on the shuffles being garbage collected to be able to release executors. If for some reason garbage collection is not cleaning up shuffles quickly enough, this option can be used to control when to time out executors even when they are storing shuffle data.
         */
        protected String shuffleTrackingTimeout = "infinity";

        /**
         * 60s	If dynamic allocation is enabled and an executor has been idle for more than this duration, the executor will be removed. For more detail, see this description.	1.2.0
         */
        protected Integer executorIdleTimeout;

        /**
         * default: infinity
         * If dynamic allocation is enabled and an executor which has cached data blocks has been idle for more than this duration, the executor will be removed.
         */
        protected String cachedExecutorIdleTimeout = "infinity";

        /**
         * default: 1
         * By default, the dynamic allocation will request enough executors to maximize the parallelism according to the number of tasks to process. While this minimizes the latency of the job, with small tasks this setting can waste a lot of resources due to executor allocation overhead, as some executor might not even do any work. This setting allows to set a ratio that will be used to reduce the number of executors w.r.t. full parallelism. Defaults to 1.0 to give maximum parallelism. 0.5 will divide the target number of executors by 2 The target number of executors computed by the dynamicAllocation can still be overridden by the spark.dynamicAllocation.minExecutors and spark.dynamicAllocation.maxExecutors settings	2.4.0
         */
        protected Float executorAllocationRatio = 1.0f;

        /**
         * default: 1s
         * If dynamic allocation is enabled and there have been pending tasks backlogged for more than this duration, new executors will be requested. For more detail, see this description.	1.2.0
         */
        protected String schedulerBacklogTimeout = "1s";

        /**
         * default: schedulerBacklogTimeout
         * Same as spark.dynamicAllocation.schedulerBacklogTimeout, but used only for subsequent executor requests. For more detail, see this description.	1.2.0
         */
        protected String sustainedSchedulerBacklogTimeout;

    }


    @JsonIgnore
    private Map<String, Object> additionalProperties = new LinkedHashMap<String, Object>();

    @JsonAnyGetter
    public Map<String, Object> getAdditionalProperties() {
        return this.additionalProperties;
    }

    @JsonAnySetter
    public void setAdditionalProperty(String name, Object value) {
        this.additionalProperties.put(name, value);
    }

    public void setAdditionalProperties(Map<String, Object> additionalProperties) {
        this.additionalProperties = additionalProperties;
    }

}
