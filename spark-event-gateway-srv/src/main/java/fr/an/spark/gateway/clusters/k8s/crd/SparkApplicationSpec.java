package fr.an.spark.gateway.clusters.k8s.crd;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.fabric8.kubernetes.api.model.KubernetesResource;
import lombok.Data;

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

}
