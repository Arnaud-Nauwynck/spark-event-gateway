package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

/** filtering options for searching k8s Nodes across clusters, passed as a POST request body. */
@NoArgsConstructor @AllArgsConstructor
public class K8sNodeFilterDTO {

    /** restrict to these cluster names, null/empty = all (k8s-backed) clusters */
    public List<String> clusterNames;

    /** case-insensitive substring match against nodeName, null/empty = any */
    public String nodeNameContains;

    /** if true, only return nodes with at least one condition NOT in the expected healthy state (Ready=True, others=False) */
    public Boolean onlyUnhealthy;

}
