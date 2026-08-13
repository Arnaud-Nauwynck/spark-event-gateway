package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

/** filtering options for searching k8s Pods across clusters, passed as a POST request body. */
@NoArgsConstructor @AllArgsConstructor
public class K8sPodFilterDTO {

    /** restrict to these cluster names, null/empty = all (k8s-backed) clusters */
    public List<String> clusterNames;

    /** case-insensitive substring match against podName, null/empty = any */
    public String podNameContains;

    /** case-insensitive substring match against nodeName, null/empty = any */
    public String nodeNameContains;

    /** case-insensitive substring match against sparkAppName, null/empty = any */
    public String sparkAppNameContains;

    /** exact match against phase (ex: "Running", "Pending", "Failed"), null/empty = any */
    public String phase;

    /** if true, only return pods with at least one container not ready or not running */
    public Boolean onlyUnhealthy;

}
