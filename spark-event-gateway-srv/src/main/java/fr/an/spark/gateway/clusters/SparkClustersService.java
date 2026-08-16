package fr.an.spark.gateway.clusters;

import fr.an.spark.gateway.clusters.k8s.K8sSparkCluster;
import fr.an.spark.gateway.clusters.localdir.LocalSparkCluster;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties.SparkClusterConfProperties;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

@Service
@Slf4j
public class SparkClustersService {

    private final Map<String, SparkCluster> clusters = new LinkedHashMap<>();

    private final ScheduledExecutorService sharedPollScheduler = Executors.newScheduledThreadPool(4,
            r -> {
                Thread t = new Thread(r, "spark-app-poller");
                t.setDaemon(true);
                return t;
            });

    // -----------------------------------------------------------------------------------------------------------------

    @Autowired
    public SparkClustersService(SparkEventAppConfigurationProperties appProps) {
        var clusterConfs = appProps.getSparkClusters();
        if (clusterConfs != null) {
            for (var clusterConf : clusterConfs) {
                var cluster = createCluster(clusterConf, appProps);
                clusters.put(clusterConf.getName(), cluster);
                if (cluster instanceof LocalSparkCluster localCluster) {
                    localCluster.startBackgroundAppScan();
                } else if (cluster instanceof K8sSparkCluster k8sCluster) {
                    k8sCluster.startBackgroundSweep();
                }
            }
        }
    }

    private SparkCluster createCluster(SparkClusterConfProperties src, SparkEventAppConfigurationProperties appProps) {
        var type = src.getType();
        return switch (type) {
            case LOCAL -> new LocalSparkCluster(src, sharedPollScheduler,
                    appProps.getLocalDirAppScanIntervalMillis(),
                    appProps.getLocalEventLogPollIntervalMillis(),
                    appProps.getLocalAppSummaryMinSaveIntervalMillis());
            case K8S -> new K8sSparkCluster(src, sharedPollScheduler,
                    appProps.getK8sEventLogPollIntervalMillis(),
                    appProps.getK8sAppSummaryMinSaveIntervalMillis());
            default -> throw new IllegalArgumentException("Unknown Spark Cluster Type: " + type);
        };
    }

    @PreDestroy
    public void shutdown() {
        sharedPollScheduler.shutdownNow();
    }

    // -----------------------------------------------------------------------------------------------------------------

    public List<SparkCluster> listClusters() {
        return new ArrayList<>(clusters.values());
    }

    public SparkCluster getCluster(String name) {
        var res = clusters.get(name);
        if (res == null) {
            throw new IllegalArgumentException("No Cluster with name: " + name);
        }
        return res;
    }

    public SparkClusterApp getClusterApp(String clusterName, String appName) {
        var cluster = getCluster(clusterName);
        return cluster.getApp(appName);
    }

}