package fr.an.spark.gateway.clusters.k8s.resources;

import fr.an.spark.gateway.dto.clusters.K8sPodEventFilterDTO;

import java.util.ArrayList;
import java.util.List;

/** matches {@link K8sPodEventInfo} against a {@link K8sPodEventFilterDTO}. */
public class K8sPodEventFilterMatcher {

    private K8sPodEventFilterMatcher() {
    }

    public static boolean matches(K8sPodEventInfo event, K8sPodEventFilterDTO filter) {
        if (filter == null) {
            return true;
        }
        if (isNotBlank(filter.type) && !filter.type.equalsIgnoreCase(event.getType())) {
            return false;
        }
        if (isNotBlank(filter.reasonContains) && !containsIgnoreCase(event.getReason(), filter.reasonContains)) {
            return false;
        }
        if (isNotBlank(filter.podNameContains) && !containsIgnoreCase(event.getInvolvedPodName(), filter.podNameContains)) {
            return false;
        }
        if (isNotBlank(filter.messageContains) && !containsIgnoreCase(event.getMessage(), filter.messageContains)) {
            return false;
        }
        return true;
    }

    /** filters events (most-recent-last input order), returning at most filter.limit matches, most-recent-first. */
    public static List<K8sPodEventInfo> filter(List<K8sPodEventInfo> events, K8sPodEventFilterDTO filter) {
        int limit = (filter != null && filter.limit != null) ? filter.limit : Integer.MAX_VALUE;
        List<K8sPodEventInfo> res = new ArrayList<>();
        for (int i = events.size() - 1; i >= 0 && res.size() < limit; i--) {
            K8sPodEventInfo event = events.get(i);
            if (matches(event, filter)) {
                res.add(event);
            }
        }
        return res;
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static boolean containsIgnoreCase(String src, String needle) {
        return src != null && src.toLowerCase().contains(needle.toLowerCase());
    }

}
