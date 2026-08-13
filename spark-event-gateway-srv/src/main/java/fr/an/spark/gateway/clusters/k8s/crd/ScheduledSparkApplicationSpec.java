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
 * ScheduledSparkApplication.spec CRD for spark-on-k8s-operator: a cron {@link #schedule} plus the
 * {@link SparkApplicationSpec} template used to create each run.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ScheduledSparkApplicationSpec implements KubernetesResource {

    /** standard cron expression, ex: "@every 1h", "0 0 * * *" */
    protected String schedule;

    protected SparkApplicationSpec template;

    protected Boolean suspend;

    /** "Allow", "Forbid", or "Replace" */
    protected String concurrencyPolicy;

    protected Integer successfulRunHistoryLimit;

    protected Integer failedRunHistoryLimit;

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
