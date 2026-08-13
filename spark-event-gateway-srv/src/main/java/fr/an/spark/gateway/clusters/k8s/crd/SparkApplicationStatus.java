package fr.an.spark.gateway.clusters.k8s.crd;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.fabric8.kubernetes.api.model.KubernetesResource;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Subset of SparkApplication.status (kubeflow spark-operator v1beta2 conventions)
 * actually used by this app: applicationId, current application state, driver info,
 * and per-executor-pod state.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SparkApplicationStatus implements KubernetesResource {

    protected String sparkApplicationId;

    protected ApplicationStateInfo applicationState;

    protected DriverInfo driverInfo;

    /** podName -> executor state. */
    protected Map<String, ExecutorState> executorState;

    public enum ExecutorState {
        PENDING,
        RUNNING,
        COMPLETED,
        FAILED,
        UNKNOWN
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ApplicationStateInfo implements KubernetesResource {
        protected ApplicationStateType state;
        protected String errorMessage;
    }

    public enum ApplicationStateType {
        NEW,
        SUBMITTED,
        RUNNING,
        COMPLETED,
        FAILED,
        SUBMISSION_FAILED,
        PENDING_RERUN,
        INVALIDATING,
        SUCCEEDING,
        FAILING,
        UNKNOWN
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DriverInfo implements KubernetesResource {
        protected String podName;
        protected String webUIAddress;
        protected String webUIServiceName;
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
