package fr.an.spark.gateway.clusters.k8s.executor;

import com.fasterxml.jackson.core.type.TypeReference;
import fr.an.spark.gateway.utils.JsonUtils;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.LocalPortForward;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.function.Function;

/**
 * Calls the Spark driver's UI REST API (ex: {@code /api/v1/applications/[app-id]/executors/[executor-id]/threads})
 * by opening a short-lived k8s port-forward onto the driver pod's UI port (default 4040), the same way
 * {@code kubectl port-forward} would - the driver's Spark UI is not otherwise reachable from outside the cluster.
 */
@Slf4j
public class K8sSparkUiPortForwardClient {

    private static final int SPARK_UI_PORT = 4040;

    private final KubernetesClient k8sClient;

    public K8sSparkUiPortForwardClient(KubernetesClient k8sClient) {
        this.k8sClient = k8sClient;
    }

    /** GETs {@code path} (ex: "/api/v1/applications/app-123/executors/0/threads") from the driver pod's Spark UI, parsed as {@code T}. */
    public <T> T getSparkUiApi(String namespace, String driverPodName, String path, Class<T> responseType) {
        return getSparkUiApi(namespace, driverPodName, path, json -> JsonUtils.parseJson(json, responseType));
    }

    /** Same as {@link #getSparkUiApi(String, String, String, Class)}, for generic response types (ex: a {@code List<...>}). */
    public <T> T getSparkUiApi(String namespace, String driverPodName, String path, TypeReference<T> responseType) {
        return getSparkUiApi(namespace, driverPodName, path, json -> JsonUtils.parseJson(json, responseType));
    }

    private <T> T getSparkUiApi(String namespace, String driverPodName, String path, Function<String, T> parser) {
        try (LocalPortForward portForward = k8sClient.pods()
                .inNamespace(namespace)
                .withName(driverPodName)
                .portForward(SPARK_UI_PORT)) {
            String url = "http://localhost:" + portForward.getLocalPort() + path;
            String json = RestClient.create().get()
                    .uri(url)
                    .retrieve()
                    .body(String.class);
            return parser.apply(json);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new IllegalArgumentException("Spark UI API not found: " + path + " on driver pod " + driverPodName, ex);
            }
            throw new RuntimeException("Failed calling Spark UI API " + path + " on driver pod " + driverPodName, ex);
        } catch (Exception ex) {
            throw new RuntimeException("Failed calling Spark UI API " + path + " on driver pod " + driverPodName, ex);
        }
    }

}
