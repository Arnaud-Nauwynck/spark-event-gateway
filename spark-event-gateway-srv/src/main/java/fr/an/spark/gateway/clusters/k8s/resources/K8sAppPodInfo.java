package fr.an.spark.gateway.clusters.k8s.resources;

/** pairs a {@link K8sPodInfo} with the Spark app name it belongs to, for cluster-wide pod listing. */
public record K8sAppPodInfo(String sparkAppName, K8sPodInfo podInfo) {
}
