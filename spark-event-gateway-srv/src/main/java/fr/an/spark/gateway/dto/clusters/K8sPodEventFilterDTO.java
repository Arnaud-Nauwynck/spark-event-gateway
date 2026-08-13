package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/** filtering options for searching k8s pod Events, passed as a POST request body. */
@NoArgsConstructor @AllArgsConstructor
public class K8sPodEventFilterDTO {

    /** "Normal" or "Warning", null/empty = any */
    public String type;

    /** case-insensitive substring match against reason (ex: "OOMKilled", "FailedScheduling"), null/empty = any */
    public String reasonContains;

    /** case-insensitive substring match against involvedPodName, null/empty = any */
    public String podNameContains;

    /** case-insensitive substring match against message, null/empty = any */
    public String messageContains;

    /** max number of matching events to return, most-recent-first. null = no limit */
    public Integer limit;

}
