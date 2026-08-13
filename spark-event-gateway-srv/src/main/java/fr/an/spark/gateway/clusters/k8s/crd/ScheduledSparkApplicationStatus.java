package fr.an.spark.gateway.clusters.k8s.crd;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.fabric8.kubernetes.api.model.KubernetesResource;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Subset of ScheduledSparkApplication.status (kubeflow spark-operator v1beta2 conventions)
 * actually used by this app: last-run bookkeeping and schedule state.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ScheduledSparkApplicationStatus implements KubernetesResource {

    protected String lastRun;

    protected String lastRunName;

    protected String nextRun;

    protected List<String> pastSuccessfulRunNames;

    protected List<String> pastFailedRunNames;

    protected ScheduleStateType scheduleState;

    public enum ScheduleStateType {
        NEW,
        VALIDATING,
        SCHEDULED,
        FAILED_VALIDATION,
        UNKNOWN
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
