package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

/** filtering options for searching k8s ScheduledSparkApplications across clusters, passed as a POST request body. */
@NoArgsConstructor @AllArgsConstructor
public class K8sScheduledSparkApplicationFilterDTO {

    /** restrict to these cluster names, null/empty = all (k8s-backed) clusters */
    public List<String> clusterNames;

    /** case-insensitive substring match against name, null/empty = any */
    public String nameContains;

    /** if true, only return suspended schedules; if false, only non-suspended; null = any */
    public Boolean suspend;

}
