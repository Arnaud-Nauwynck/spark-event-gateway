package fr.an.spark.gateway.rest;

import fr.an.spark.gateway.clusters.SparkAppNamePatternDetector;
import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClustersService;
import fr.an.spark.gateway.clusters.k8s.K8sSparkCluster;
import fr.an.spark.gateway.clusters.k8s.K8sSparkClusterApp;
import fr.an.spark.gateway.clusters.k8s.resources.K8sNodeFilterMatcher;
import fr.an.spark.gateway.clusters.k8s.resources.K8sPodEventFilterMatcher;
import fr.an.spark.gateway.clusters.k8s.resources.K8sPodEventInfo;
import fr.an.spark.gateway.clusters.k8s.resources.K8sPodFilterMatcher;
import fr.an.spark.gateway.clusters.k8s.resources.K8sScheduledSparkApplicationFilterMatcher;
import fr.an.spark.gateway.dto.clusters.K8sNodeFilterDTO;
import fr.an.spark.gateway.dto.clusters.K8sNodeSummaryDTO;
import fr.an.spark.gateway.dto.clusters.K8sPodEventFilterDTO;
import fr.an.spark.gateway.dto.clusters.K8sPodEventSummaryDTO;
import fr.an.spark.gateway.dto.clusters.K8sPodFilterDTO;
import fr.an.spark.gateway.dto.clusters.K8sPodSummaryDTO;
import fr.an.spark.gateway.dto.clusters.K8sScheduledSparkApplicationFilterDTO;
import fr.an.spark.gateway.dto.clusters.K8sScheduledSparkApplicationSummaryDTO;
import fr.an.spark.gateway.dto.clusters.SparkAppNamePatternDTO;
import fr.an.spark.gateway.dto.clusters.SparkClusterDTO;
import fr.an.spark.gateway.dto.clusters.SqlExecutionEventsDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkAppCommentCreateDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkAppCommentDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkAppSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO;
import fr.an.spark.gateway.dto.executor.ExecutorThreadsDumpDTO;
import fr.an.spark.gateway.dto.sql.NodeDuplicatesWithinSqlExecAnalysisDTO;
import fr.an.spark.gateway.utils.DtoMapper;
import fr.an.spark.gateway.utils.LsUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping(path = "/api/spark-apps")
@RequiredArgsConstructor
@Slf4j
public class SparkAppsRestController {

    private final SparkClustersService sparkAppsDiscoveryService;
    private final DtoMapper dtoMapper;

    @GetMapping("/clusters")
    public List<SparkClusterDTO> listClusters() {
        var tmpres = sparkAppsDiscoveryService.listClusters();
        return dtoMapper.map(tmpres, SparkClusterDTO.class);
    }

    @GetMapping("/cluster/{clusterName}")
    public SparkClusterDTO getCluster(@PathVariable("clusterName") String clusterName) {
        var tmpres = sparkAppsDiscoveryService.getCluster(clusterName);
        return dtoMapper.map(tmpres, SparkClusterDTO.class);
    }

    @GetMapping("/cluster/{clusterName}/spark-apps")
    public List<SparkAppSummaryDTO> listClusterSparkAppSummaries(
            @PathVariable("clusterName") String clusterName,
            @RequestParam(name = "day", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day) {
        var cluster = sparkAppsDiscoveryService.getCluster(clusterName);
        if (day != null) {
            return cluster.listPastDayApps(day);
        }
        var apps = cluster.listApps();
        return LsUtils.map(apps, app -> app.toAppSummaryDTO());
    }

    @GetMapping("/cluster/{clusterName}/spark-app/{sparkAppName}/event-summaries")
    public List<SparkEventSummaryDTO> sparkAppEventSummaries(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName,
            @RequestParam(name="from", required = false) int from,
            @RequestParam(name="limit", required = false, defaultValue = "1000") int limit
            ) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        return app.listSparkEventSummaryDTOs(from, limit);
    }

    @GetMapping(path = "/cluster/{clusterName}/spark-app/{sparkAppName}/sql/{sqlId}/events")
    public SqlExecutionEventsDTO getSqlExecutionEvents(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName,
            @PathVariable("sqlId") long sqlId) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        return app.getSqlExecutionEvents(sqlId);
    }

    @GetMapping("/cluster/{clusterName}/spark-app-name-patterns")
    public List<SparkAppNamePatternDTO> listClusterSparkAppNamePatterns(
            @PathVariable("clusterName") String clusterName,
            @RequestParam(name = "fromDay") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDay,
            @RequestParam(name = "toDay") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDay) {
        var cluster = sparkAppsDiscoveryService.getCluster(clusterName);
        Set<String> appNames = new LinkedHashSet<>();
        LocalDate today = LocalDate.now();
        for (LocalDate day = fromDay; !day.isAfter(toDay); day = day.plusDays(1)) {
            if (day.equals(today)) {
                for (var app : cluster.listApps()) {
                    appNames.add(app.appName);
                }
            } else {
                for (var appSummary : cluster.listPastDayApps(day)) {
                    appNames.add(appSummary.sparkAppName);
                }
            }
        }
        return SparkAppNamePatternDetector.detectPatterns(appNames);
    }

    @GetMapping("/cluster/{clusterName}/spark-apps-by-name-pattern")
    public List<SparkAppSummaryDTO> listClusterSparkAppSummariesByNamePattern(
            @PathVariable("clusterName") String clusterName,
            @RequestParam(name = "pattern") String pattern,
            @RequestParam(name = "fromDay") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDay,
            @RequestParam(name = "toDay") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDay) {
        var cluster = sparkAppsDiscoveryService.getCluster(clusterName);
        List<SparkAppSummaryDTO> res = new ArrayList<>();
        for (LocalDate day = fromDay; !day.isAfter(toDay); day = day.plusDays(1)) {
            for (var appSummary : cluster.listPastDayApps(day)) {
                if (SparkAppNamePatternDetector.patternOf(appSummary.sparkAppName).equals(pattern)) {
                    res.add(appSummary);
                }
            }
        }
        return res;
    }

    @PostMapping(path = "/k8s-nodes/search")
    public List<K8sNodeSummaryDTO> searchK8sNodes(
            @RequestParam(name = "clusterName", required = false) String clusterName,
            @RequestBody(required = false) K8sNodeFilterDTO filter) {
        List<SparkCluster> clusters = (clusterName != null)
                ? List.of(sparkAppsDiscoveryService.getCluster(clusterName))
                : sparkAppsDiscoveryService.listClusters();

        List<K8sNodeSummaryDTO> res = new ArrayList<>();
        for (var cluster : clusters) {
            if (filter != null && filter.clusterNames != null && !filter.clusterNames.isEmpty()
                    && !filter.clusterNames.contains(cluster.clusterName)) {
                continue;
            }
            for (var node : cluster.listK8sNodes()) {
                var dto = K8sNodeFilterMatcher.toDTO(cluster.clusterName, node);
                if (K8sNodeFilterMatcher.matches(dto, filter)) {
                    res.add(dto);
                }
            }
        }
        return res;
    }

    @PostMapping(path = "/k8s-pods/search")
    public List<K8sPodSummaryDTO> searchK8sPods(
            @RequestParam(name = "clusterName", required = false) String clusterName,
            @RequestBody(required = false) K8sPodFilterDTO filter) {
        List<SparkCluster> clusters = (clusterName != null)
                ? List.of(sparkAppsDiscoveryService.getCluster(clusterName))
                : sparkAppsDiscoveryService.listClusters();

        List<K8sPodSummaryDTO> res = new ArrayList<>();
        for (var cluster : clusters) {
            if (filter != null && filter.clusterNames != null && !filter.clusterNames.isEmpty()
                    && !filter.clusterNames.contains(cluster.clusterName)) {
                continue;
            }
            for (var appPod : cluster.listK8sPods()) {
                var dto = K8sPodFilterMatcher.toDTO(cluster.clusterName, appPod);
                if (K8sPodFilterMatcher.matches(dto, filter)) {
                    res.add(dto);
                }
            }
        }
        return res;
    }

    @PostMapping(path = "/cluster/{clusterName}/pods/search")
    public List<K8sPodSummaryDTO> searchClusterK8sPods(
            @PathVariable("clusterName") String clusterName,
            @RequestBody(required = false) K8sPodFilterDTO filter) {
        var cluster = sparkAppsDiscoveryService.getCluster(clusterName);
        List<K8sPodSummaryDTO> res = new ArrayList<>();
        for (var appPod : cluster.listK8sPods()) {
            var dto = K8sPodFilterMatcher.toDTO(cluster.clusterName, appPod);
            if (K8sPodFilterMatcher.matches(dto, filter)) {
                res.add(dto);
            }
        }
        return res;
    }

    @PostMapping(path = "/cluster/{clusterName}/nodes/search")
    public List<K8sNodeSummaryDTO> searchClusterK8sNodes(
            @PathVariable("clusterName") String clusterName,
            @RequestBody(required = false) K8sNodeFilterDTO filter) {
        var cluster = sparkAppsDiscoveryService.getCluster(clusterName);
        List<K8sNodeSummaryDTO> res = new ArrayList<>();
        for (var node : cluster.listK8sNodes()) {
            var dto = K8sNodeFilterMatcher.toDTO(cluster.clusterName, node);
            if (K8sNodeFilterMatcher.matches(dto, filter)) {
                res.add(dto);
            }
        }
        return res;
    }

    @PostMapping(path = "/k8s-scheduled-spark-applications/search")
    public List<K8sScheduledSparkApplicationSummaryDTO> searchK8sScheduledSparkApplications(
            @RequestParam(name = "clusterName", required = false) String clusterName,
            @RequestBody(required = false) K8sScheduledSparkApplicationFilterDTO filter) {
        List<SparkCluster> clusters = (clusterName != null)
                ? List.of(sparkAppsDiscoveryService.getCluster(clusterName))
                : sparkAppsDiscoveryService.listClusters();

        List<K8sScheduledSparkApplicationSummaryDTO> res = new ArrayList<>();
        for (var cluster : clusters) {
            if (filter != null && filter.clusterNames != null && !filter.clusterNames.isEmpty()
                    && !filter.clusterNames.contains(cluster.clusterName)) {
                continue;
            }
            for (var info : cluster.listK8sScheduledSparkApplications()) {
                var dto = K8sScheduledSparkApplicationFilterMatcher.toDTO(cluster.clusterName, info);
                if (K8sScheduledSparkApplicationFilterMatcher.matches(dto, filter)) {
                    res.add(dto);
                }
            }
        }
        return res;
    }

    @PostMapping(path = "/cluster/{clusterName}/scheduled-spark-applications/search")
    public List<K8sScheduledSparkApplicationSummaryDTO> searchClusterK8sScheduledSparkApplications(
            @PathVariable("clusterName") String clusterName,
            @RequestBody(required = false) K8sScheduledSparkApplicationFilterDTO filter) {
        var cluster = sparkAppsDiscoveryService.getCluster(clusterName);
        List<K8sScheduledSparkApplicationSummaryDTO> res = new ArrayList<>();
        for (var info : cluster.listK8sScheduledSparkApplications()) {
            var dto = K8sScheduledSparkApplicationFilterMatcher.toDTO(cluster.clusterName, info);
            if (K8sScheduledSparkApplicationFilterMatcher.matches(dto, filter)) {
                res.add(dto);
            }
        }
        return res;
    }

    @PostMapping(path = "/cluster/{clusterName}/spark-app/{sparkAppName}/k8s-pod-events/search")
    public List<K8sPodEventSummaryDTO> searchK8sPodEvents(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName,
            @RequestBody(required = false) K8sPodEventFilterDTO filter) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        if (!(app instanceof K8sSparkClusterApp k8sApp)) {
            throw new IllegalArgumentException("Not a k8s Spark app: " + clusterName + "/" + sparkAppName);
        }
        List<K8sPodEventInfo> matched = K8sPodEventFilterMatcher.filter(k8sApp.getRecentPodEvents(), filter);
        return dtoMapper.map(matched, K8sPodEventSummaryDTO.class);
    }

    @GetMapping("/cluster/{clusterName}/spark-app/{sparkAppName}/comments")
    public List<SparkAppCommentDTO> listComments(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        return app.listComments();
    }

    @PostMapping("/cluster/{clusterName}/spark-app/{sparkAppName}/comments")
    public SparkAppCommentDTO addComment(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName,
            @RequestBody SparkAppCommentCreateDTO req) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        return app.addComment(req);
    }

    @PutMapping("/cluster/{clusterName}/spark-app/{sparkAppName}/comments/{commentId}")
    public SparkAppCommentDTO updateComment(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName,
            @PathVariable("commentId") String commentId,
            @RequestBody SparkAppCommentCreateDTO req) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        return app.updateComment(commentId, req);
    }

    @DeleteMapping("/cluster/{clusterName}/spark-app/{sparkAppName}/comments/{commentId}")
    public void deleteComment(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName,
            @PathVariable("commentId") String commentId) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        app.deleteComment(commentId);
    }

    @GetMapping(path = "/cluster/{clusterName}/spark-app/{sparkAppName}/executor/{executorId}/threads")
    public ExecutorThreadsDumpDTO getExecutorThreadsDump(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName,
            @PathVariable("executorId") String executorId) {
        var cluster = requireK8sCluster(clusterName);
        var app = requireK8sApp(clusterName, sparkAppName);
        return cluster.getExecutorThreadsDump(app, executorId);
    }

    @GetMapping(path = "/cluster/{clusterName}/spark-app/{sparkAppName}/executors/threads")
    public List<ExecutorThreadsDumpDTO> getAllExecutorsThreadsDump(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName) {
        var cluster = requireK8sCluster(clusterName);
        var app = requireK8sApp(clusterName, sparkAppName);
        return cluster.getAllExecutorsThreadsDump(app);
    }

    private K8sSparkCluster requireK8sCluster(String clusterName) {
        var cluster = sparkAppsDiscoveryService.getCluster(clusterName);
        if (!(cluster instanceof K8sSparkCluster k8sCluster)) {
            throw new IllegalArgumentException("Not a k8s Spark cluster: " + clusterName);
        }
        return k8sCluster;
    }

    private K8sSparkClusterApp requireK8sApp(String clusterName, String sparkAppName) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        if (!(app instanceof K8sSparkClusterApp k8sApp)) {
            throw new IllegalArgumentException("Not a k8s Spark app: " + clusterName + "/" + sparkAppName);
        }
        return k8sApp;
    }

    @GetMapping(path = "/cluster/{clusterName}/spark-app/{sparkAppName}/sql/{sqlId}/node-duplicates-analysis")
    public NodeDuplicatesWithinSqlExecAnalysisDTO analyseNodeDuplicatesWithinSqlExec(
            @PathVariable("clusterName") String clusterName,
            @PathVariable("sparkAppName") String sparkAppName,
            @PathVariable("sqlId") long sqlId) {
        var app = sparkAppsDiscoveryService.getClusterApp(clusterName, sparkAppName);
        return app.analyseNodeDuplicatesWithinSqlExec(sqlId);
    }

}
