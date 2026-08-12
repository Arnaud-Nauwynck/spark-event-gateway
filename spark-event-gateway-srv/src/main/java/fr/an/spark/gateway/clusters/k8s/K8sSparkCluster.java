package fr.an.spark.gateway.clusters.k8s;

import com.azure.identity.DefaultAzureCredentialBuilder;
import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClusterApp;
import fr.an.spark.gateway.clusters.k8s.crd.SparkApplication;
import fr.an.spark.gateway.clusters.k8s.crd.SparkApplicationList;
import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteDir;
import fr.an.spark.gateway.clusters.remotedir.AdlsGen2RemoteDir;
import fr.an.spark.gateway.clusters.remotedir.HadoopRemoteDir;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties.SparkClusterConfProperties;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;
import io.fabric8.kubernetes.client.informers.ResourceEventHandler;
import io.fabric8.kubernetes.client.informers.SharedIndexInformer;
import lombok.extern.slf4j.Slf4j;
import org.apache.hadoop.conf.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * SparkCluster tracking Spark applications submitted to a Kubernetes cluster via the
 * kubeflow spark-operator {@code SparkApplication} CRD. A fabric8 {@link SharedIndexInformer}
 * watches SparkApplication resources in real time and synchronizes each corresponding
 * {@link K8sSparkClusterApp}'s k8s-sourced state (applicationId, application state, per-executor-pod
 * state). Spark event logs (read from a shared history dir, typically hdfs://, s3a://, abfss://, ...)
 * are read lazily through the generic {@link AbstractRemoteDir} abstraction (backed by
 * {@link HadoopRemoteDir} for hdfs://, s3a://, ..., or an Azure Data Lake Storage Gen2 implementation
 * for abfs://, abfss://), and only enrich the app model further once its event logs exist.
 */
@Slf4j
public class K8sSparkCluster extends SparkCluster {

    protected final KubernetesClient k8sClient;
    protected final String k8sNamespace;

    protected final AbstractRemoteDir eventLogDir;

    protected final SharedIndexInformer<SparkApplication> sparkApplicationInformer;

    // -----------------------------------------------------------------------------------------------------------------

    public K8sSparkCluster(SparkClusterConfProperties src) {
        super(src);
        this.k8sNamespace = src.getK8sNamespace();
        this.k8sClient = createKubernetesClient(src);

        String eventLogDirUri = Objects.requireNonNull(src.getEventLogDirUri(),
                "eventLogDirUri is required for Spark Cluster type SparkEventLogDir_K8s: " + clusterName);
        this.eventLogDir = createEventLogDir(eventLogDirUri, src);

        this.sparkApplicationInformer = createSparkApplicationInformer();
    }

    protected SharedIndexInformer<SparkApplication> createSparkApplicationInformer() {
        var client = k8sClient.resources(SparkApplication.class, SparkApplicationList.class);
        var operation = (k8sNamespace != null) ? client.inNamespace(k8sNamespace) : client.inAnyNamespace();
        SharedIndexInformer<SparkApplication> informer = operation.inform(new ResourceEventHandler<SparkApplication>() {
            @Override
            public void onAdd(SparkApplication obj) {
                onSparkApplicationAddOrUpdate(obj);
            }

            @Override
            public void onUpdate(SparkApplication oldObj, SparkApplication newObj) {
                onSparkApplicationAddOrUpdate(newObj);
            }

            @Override
            public void onDelete(SparkApplication obj, boolean deletedFinalStateUnknown) {
                onSparkApplicationDelete(obj);
            }
        });
        informer.start();
        return informer;
    }

    protected void onSparkApplicationAddOrUpdate(SparkApplication resource) {
        String sparkAppName = resource.getMetadata().getName();
        synchronized (appListLock) {
            var app = (K8sSparkClusterApp) _cachedApps.computeIfAbsent(sparkAppName,
                    k -> new K8sSparkClusterApp(this, sparkAppName, eventLogDir.child(sparkAppName)));
            app.syncFromK8sResource(resource);
        }
        log.debug("SparkApplication {} added/updated in cluster {}", sparkAppName, clusterName);
    }

    protected void onSparkApplicationDelete(SparkApplication resource) {
        String sparkAppName = resource.getMetadata().getName();
        // NB: keep the cached app around (its event logs may still be readable/useful after
        // the SparkApplication CR is deleted), just no k8s-sourced state will be refreshed for it.
        log.debug("SparkApplication {} deleted in cluster {}", sparkAppName, clusterName);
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
        // app discovery/removal is driven in real time by the SparkApplication Informer
        // (see onSparkApplicationAddOrUpdate/onSparkApplicationDelete), not by polling here.
        synchronized (appListLock) {
            return new ArrayList<>(_cachedApps.values());
        }
    }

    public void close() {
        sparkApplicationInformer.close();
        k8sClient.close();
    }

}
