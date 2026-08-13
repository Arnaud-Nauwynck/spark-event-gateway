package fr.an.spark.gateway.clusters.k8s.crd;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.fabric8.kubernetes.api.model.KubernetesResource;
import lombok.Data;

import java.util.Map;

/**
 * Minimal subset of SparkApplication.spec actually used by this app.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SparkApplicationSpec implements KubernetesResource {

    protected String type; // "Java","Scala","Python","R"
    protected String mode; // "cluster","client"
    protected String image;
    protected String mainApplicationFile;
    protected String mainClass;

    /** freeform spark.* properties, ex: "spark.kubernetes.driver.request.cores", "spark.executor.memory", ... */
    protected Map<String, String> sparkConf;

    protected DynamicAllocation dynamicAllocation;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DynamicAllocation implements KubernetesResource {
        protected Boolean enabled;
        protected Integer initialExecutors;
        protected Integer minExecutors;
        protected Integer maxExecutors;
        protected Boolean shuffleTrackingEnabled;
        protected String shuffleTrackingTimeout;
    }

}
