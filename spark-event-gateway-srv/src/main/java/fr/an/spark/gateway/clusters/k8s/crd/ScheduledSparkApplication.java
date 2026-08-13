package fr.an.spark.gateway.clusters.k8s.crd;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Kind;
import io.fabric8.kubernetes.model.annotation.Plural;
import io.fabric8.kubernetes.model.annotation.Singular;
import io.fabric8.kubernetes.model.annotation.Version;

/**
 * fabric8 CustomResource binding for the kubeflow spark-operator ScheduledSparkApplication CRD
 * (group sparkoperator.k8s.io, version v1beta2): a cron-scheduled template that the operator uses
 * to periodically create {@link SparkApplication} runs. Only the fields this app actually reads
 * are modeled in {@link ScheduledSparkApplicationSpec} / {@link ScheduledSparkApplicationStatus}.
 */
@Group("sparkoperator.k8s.io")
@Version("v1beta2")
@Kind("ScheduledSparkApplication")
@Singular("scheduledsparkapplication")
@Plural("scheduledsparkapplications")
public class ScheduledSparkApplication extends CustomResource<ScheduledSparkApplicationSpec, ScheduledSparkApplicationStatus> implements Namespaced {
}
