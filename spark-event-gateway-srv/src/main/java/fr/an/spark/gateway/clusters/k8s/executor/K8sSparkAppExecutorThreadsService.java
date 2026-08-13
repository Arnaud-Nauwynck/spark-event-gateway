package fr.an.spark.gateway.clusters.k8s.executor;

import com.fasterxml.jackson.core.type.TypeReference;
import fr.an.spark.gateway.clusters.k8s.K8sSparkClusterApp;
import fr.an.spark.gateway.dto.executor.ExecutorThreadsDumpDTO;
import fr.an.spark.gateway.dto.executor.ThreadDumpDTO;
import fr.an.spark.gateway.utils.LsUtils;
import io.fabric8.kubernetes.client.KubernetesClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Fetches live thread dumps for a {@link K8sSparkClusterApp}'s driver/executors, by port-forwarding
 * onto the driver pod's Spark UI (the driver serves the {@code /threads} REST API for itself and for
 * every executor it knows about, so only the driver pod ever needs to be forwarded to).
 */
public class K8sSparkAppExecutorThreadsService {

    private static final TypeReference<List<ThreadDumpDTO>> THREAD_DUMP_LIST_TYPE = new TypeReference<>() {
    };

    private final K8sSparkUiPortForwardClient portForwardClient;

    public K8sSparkAppExecutorThreadsService(KubernetesClient k8sClient) {
        this.portForwardClient = new K8sSparkUiPortForwardClient(k8sClient);
    }

    public ExecutorThreadsDumpDTO getExecutorThreadsDump(K8sSparkClusterApp app, String executorId) {
        List<ThreadDumpDTO> threads = fetchThreads(app, executorId);
        return new ExecutorThreadsDumpDTO(executorId, threads);
    }

    public List<ExecutorThreadsDumpDTO> getAllExecutorsThreadsDump(K8sSparkClusterApp app) {
        List<String> executorIds = new ArrayList<>();
        executorIds.add("driver");
        var summary = app.toAppSummaryDTO();
        if (summary != null && summary.executorSummaries != null) {
            executorIds.addAll(LsUtils.map(summary.executorSummaries, e -> e.executorId));
        }
        List<ExecutorThreadsDumpDTO> res = new ArrayList<>();
        for (String executorId : executorIds) {
            res.add(getExecutorThreadsDump(app, executorId));
        }
        return res;
    }

    private List<ThreadDumpDTO> fetchThreads(K8sSparkClusterApp app, String executorId) {
        String applicationId = Objects.requireNonNull(app.getApplicationId(),
                "Unknown spark applicationId yet for " + app.appKey + ", cannot fetch thread dumps");
        String driverPodName = Objects.requireNonNull(app.getDriverPodName(),
                "Unknown driver pod yet for " + app.appKey + ", cannot fetch thread dumps");
        String namespace = Objects.requireNonNull(app.getK8sNamespace(),
                "Unknown k8s namespace yet for " + app.appKey + ", cannot fetch thread dumps");
        String path = "/api/v1/applications/" + applicationId + "/executors/" + executorId + "/threads";
        return portForwardClient.getSparkUiApi(namespace, driverPodName, path, THREAD_DUMP_LIST_TYPE);
    }

}
