package fr.an.spark.gateway.clusters.k8s;

import com.azure.identity.DefaultAzureCredentialBuilder;
import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClusterApp;
import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteDir;
import fr.an.spark.gateway.clusters.remotedir.AdlsGen2RemoteDir;
import fr.an.spark.gateway.clusters.remotedir.HadoopRemoteDir;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties.SparkClusterConfProperties;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;
import lombok.extern.slf4j.Slf4j;
import org.apache.hadoop.conf.Configuration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * SparkCluster reading Spark event logs from a history dir (typically hdfs://, s3a://, abfss://, ...)
 * shared by Spark applications running on a Kubernetes cluster. The fabric8 {@link KubernetesClient}
 * is kept for cluster/pod metadata (ex: future use, checking running drivers), while the event
 * log files themselves are read through the generic {@link AbstractRemoteDir} abstraction
 * (backed by {@link HadoopRemoteDir} for hdfs://, s3a://, ..., or an Azure Data Lake Storage
 * Gen2 implementation for abfs://, abfss://).
 */
@Slf4j
public class K8sSparkCluster extends SparkCluster {

    protected final KubernetesClient k8sClient;
    protected final String k8sNamespace;

    protected final AbstractRemoteDir eventLogDir;

    // @GuardedBy("appListLock")
    protected long lastScanAppListsTime;
    // @GuardedBy("appListLock")
    protected long maxCachedAppsAgeMillis = 60_000;

    // -----------------------------------------------------------------------------------------------------------------

    public K8sSparkCluster(SparkClusterConfProperties src) {
        super(src);
        this.k8sNamespace = src.getK8sNamespace();
        this.k8sClient = createKubernetesClient(src);

        String eventLogDirUri = Objects.requireNonNull(src.getEventLogDirUri(),
                "eventLogDirUri is required for Spark Cluster type SparkEventLogDir_K8s: " + clusterName);
        this.eventLogDir = createEventLogDir(eventLogDirUri, src);
    }

    protected static AbstractRemoteDir createEventLogDir(String eventLogDirUri, SparkClusterConfProperties src) {
        if (eventLogDirUri.startsWith("abfs://") || eventLogDirUri.startsWith("abfss://")) {
            String accountUrl = Objects.requireNonNull(src.getAdlsAccountUrl(),
                    "adlsAccountUrl is required for eventLogDirUri scheme abfs(s)://: " + eventLogDirUri);
            String fileSystemName = Objects.requireNonNull(src.getAdlsFileSystemName(),
                    "adlsFileSystemName is required for eventLogDirUri scheme abfs(s)://: " + eventLogDirUri);
            String dirPath = extractAdlsDirPath(eventLogDirUri);
            var credential = new DefaultAzureCredentialBuilder().build();
            return AdlsGen2RemoteDir.create(accountUrl, fileSystemName, dirPath, credential);
        }
        // default: delegate to Hadoop FileSystem (hdfs://, s3a://, ...)
        return HadoopRemoteDir.create(eventLogDirUri, new Configuration());
    }

    private static String extractAdlsDirPath(String eventLogDirUri) {
        // ex: abfss://<filesystem>@<account>.dfs.core.windows.net/some/dir -> "some/dir"
        int idx = eventLogDirUri.indexOf(".dfs.core.windows.net");
        if (idx < 0) {
            return "";
        }
        int pathStart = eventLogDirUri.indexOf('/', idx);
        if (pathStart < 0 || pathStart + 1 >= eventLogDirUri.length()) {
            return "";
        }
        return eventLogDirUri.substring(pathStart + 1);
    }

    protected static KubernetesClient createKubernetesClient(SparkClusterConfProperties src) {
        Config config = Config.autoConfigure(src.getK8sContext());
        if (src.getK8sNamespace() != null) {
            config.setNamespace(src.getK8sNamespace());
        }
        return new KubernetesClientBuilder().withConfig(config).build();
    }

    // -----------------------------------------------------------------------------------------------------------------

    @Override
    public List<SparkClusterApp> listApps() {
        long now = System.currentTimeMillis();
        synchronized (appListLock) {
            if (lastScanAppListsTime == 0 || (now - lastScanAppListsTime) > maxCachedAppsAgeMillis) {
                // rescan list of spark app names present in the shared event-log dir
                List<String> appDirNames = eventLogDir.listChildDirNames();

                Set<String> remainAppNames = new HashSet<>(_cachedApps.keySet());
                for (String sparkAppName : appDirNames) {
                    remainAppNames.remove(sparkAppName);
                    var app = _cachedApps.computeIfAbsent(sparkAppName,
                            k -> new K8sSparkClusterApp(this, sparkAppName, eventLogDir.child(sparkAppName)));
                    app.toAppSummaryDTO(); // eager load
                }

                // maybe remove cachedApp that are no longer present
                if (!remainAppNames.isEmpty()) {
                    for (var remainAppName : remainAppNames) {
                        _cachedApps.remove(remainAppName);
                    }
                }
                this.lastScanAppListsTime = now;
            }
            return new ArrayList<>(_cachedApps.values());
        }
    }

}
