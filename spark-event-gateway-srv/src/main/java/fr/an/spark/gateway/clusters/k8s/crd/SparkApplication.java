package fr.an.spark.gateway.clusters.k8s.crd;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Kind;
import io.fabric8.kubernetes.model.annotation.Plural;
import io.fabric8.kubernetes.model.annotation.Singular;
import io.fabric8.kubernetes.model.annotation.Version;

/**
 * fabric8 CustomResource binding for the kubeflow spark-operator SparkApplication CRD
 * (group sparkoperator.k8s.io, version v1beta2). Only the fields this app actually reads
 * are modeled in {@link SparkApplicationSpec} / {@link SparkApplicationStatus}.
 */
@Group("sparkoperator.k8s.io")
@Version("v1beta2")
@Kind("SparkApplication")
@Singular("sparkapplication")
@Plural("sparkapplications")
public class SparkApplication extends CustomResource<SparkApplicationSpec, SparkApplicationStatus> implements Namespaced {
}
