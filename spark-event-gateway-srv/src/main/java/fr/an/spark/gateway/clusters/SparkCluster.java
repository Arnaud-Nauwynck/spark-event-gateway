package fr.an.spark.gateway.clusters;

import fr.an.spark.gateway.clusters.k8s.resources.K8sAppPodInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sNodeInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sScheduledSparkApplicationInfo;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties.SparkClusterConfProperties;
import fr.an.spark.gateway.dto.eventSummary.SparkAppSummaryDTO;
import fr.an.spark.gateway.utils.LsUtils;
import lombok.Getter;
import lombok.val;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public abstract class SparkCluster {

    public final String clusterName;

    @Getter
    protected final TopEventSummariesRetainConf topEventSummariesRetainPolicy = new TopEventSummariesRetainConf();

    // -----------------------------------------------------------------------------------------------------------------

    public SparkCluster(SparkClusterConfProperties src) {
        this.clusterName = src.getName();
    }

    // -----------------------------------------------------------------------------------------------------------------

    public abstract List<SparkClusterApp> listApps();

    public SparkClusterApp getApp(String appName) {
        var ls = listApps();
        var found = LsUtils.findFirst(ls, app -> app.appName.equals(appName));
        if (found == null) {
            throw new IllegalArgumentException("No App with name: " + appName + " in Cluster: " + clusterName);
        }
        return found;
    }

    /** Persisted app summaries for a past day, for clusters that support day-partitioned persistence. */
    public List<SparkAppSummaryDTO> listPastDayApps(LocalDate day) {
        return List.of();
    }

    /** cluster-wide k8s Nodes, for clusters backed by a k8s Nodes Informer. Empty for non-k8s clusters. */
    public List<K8sNodeInfo> listK8sNodes() {
        return List.of();
    }

    /** cluster-wide k8s driver/executor Pods (across all apps), for clusters backed by a k8s Pods Informer. Empty for non-k8s clusters. */
    public List<K8sAppPodInfo> listK8sPods() {
        return List.of();
    }

    /** cluster-wide k8s ScheduledSparkApplications, for clusters backed by a k8s ScheduledSparkApplications Informer. Empty for non-k8s clusters. */
    public List<K8sScheduledSparkApplicationInfo> listK8sScheduledSparkApplications() {
        return List.of();
    }
}
