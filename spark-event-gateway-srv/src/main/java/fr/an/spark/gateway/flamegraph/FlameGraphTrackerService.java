package fr.an.spark.gateway.flamegraph;

import fr.an.spark.gateway.clusters.SparkClustersService;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphCreateDTO;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphDetailDTO;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphStatus;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphSummaryDTO;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Stateful registry of named {@link FlameGraphTracker}s. Each tracker periodically polls all
 * executors' and the driver's live thread dumps for one Spark app, and merges the sampled stack
 * traces into two flame graph trees (executors merged together, driver kept separate). Trackers
 * are persisted as one json file per name under {@code app.flameGraphOutputDir}, and reloaded
 * (as STOPPED) on startup.
 */
@Service
@Slf4j
public class FlameGraphTrackerService {

    private final SparkClustersService clustersService;
    private final FlameGraphStore store;

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4,
            r -> {
                Thread t = new Thread(r, "flame-graph-poller");
                t.setDaemon(true);
                return t;
            });

    private final Object lock = new Object();

    // @GuardedBy("lock")
    private final Map<String, FlameGraphTracker> trackers = new LinkedHashMap<>();

    // -----------------------------------------------------------------------------------------------------------------

    @Autowired
    public FlameGraphTrackerService(SparkClustersService clustersService, SparkEventAppConfigurationProperties appProps) {
        this.clustersService = clustersService;
        this.store = new FlameGraphStore(new File(appProps.getFlameGraphOutputDir()));
        reloadPersisted();
    }

    private void reloadPersisted() {
        for (String name : store.listNames()) {
            FlameGraphDetailDTO detail = store.read(name);
            if (detail == null) {
                continue;
            }
            var s = detail.summary;
            var tracker = new FlameGraphTracker(s.name, s.clusterName, s.sparkAppName, s.pollIntervalMillis,
                    s.createdAtEpochMillis, detail.executorsRoot, detail.driverRoot,
                    s.sampleCount, s.lastPolledAtEpochMillis, s.lastErrorMessage);
            tracker.setStatus(FlameGraphStatus.STOPPED); // never auto-resume polling on startup
            trackers.put(name, tracker);
        }
    }

    // -----------------------------------------------------------------------------------------------------------------

    public FlameGraphSummaryDTO create(FlameGraphCreateDTO req) {
        synchronized (lock) {
            if (trackers.containsKey(req.name)) {
                throw new IllegalArgumentException("FlameGraph already exists with name: " + req.name);
            }
            var tracker = new FlameGraphTracker(req.name, req.clusterName, req.sparkAppName, req.pollIntervalMillis);
            trackers.put(req.name, tracker);
            persist(tracker);
            return tracker.toSummaryDTO();
        }
    }

    public List<FlameGraphSummaryDTO> listSummaries() {
        synchronized (lock) {
            List<FlameGraphSummaryDTO> res = new ArrayList<>(trackers.size());
            for (var tracker : trackers.values()) {
                res.add(tracker.toSummaryDTO());
            }
            return res;
        }
    }

    public FlameGraphDetailDTO getDetail(String name) {
        return getTracker(name).toDetailDTO();
    }

    public FlameGraphSummaryDTO start(String name) {
        synchronized (lock) {
            var tracker = getTracker(name);
            if (tracker.getStatus() == FlameGraphStatus.RUNNING) {
                return tracker.toSummaryDTO();
            }
            tracker.setStatus(FlameGraphStatus.RUNNING);
            tracker.scheduledFuture = scheduler.scheduleWithFixedDelay(
                    () -> pollAndPersist(tracker),
                    0, Math.max(1, tracker.pollIntervalMillis), TimeUnit.MILLISECONDS);
            return tracker.toSummaryDTO();
        }
    }

    public FlameGraphSummaryDTO suspend(String name) {
        synchronized (lock) {
            var tracker = getTracker(name);
            cancelSchedule(tracker);
            tracker.setStatus(FlameGraphStatus.SUSPENDED);
            return tracker.toSummaryDTO();
        }
    }

    public void delete(String name) {
        synchronized (lock) {
            var tracker = getTracker(name);
            cancelSchedule(tracker);
            trackers.remove(name);
            store.delete(name);
        }
    }

    private void cancelSchedule(FlameGraphTracker tracker) {
        if (tracker.scheduledFuture != null) {
            tracker.scheduledFuture.cancel(false);
            tracker.scheduledFuture = null;
        }
    }

    private FlameGraphTracker getTracker(String name) {
        synchronized (lock) {
            var tracker = trackers.get(name);
            if (tracker == null) {
                throw new IllegalArgumentException("No FlameGraph with name: " + name);
            }
            return tracker;
        }
    }

    private void pollAndPersist(FlameGraphTracker tracker) {
        try {
            tracker.poll(clustersService);
            persist(tracker);
        } catch (Exception ex) {
            log.warn("FlameGraph {}: unexpected error during scheduled poll: {}", tracker.name, ex.getMessage(), ex);
        }
    }

    private void persist(FlameGraphTracker tracker) {
        store.write(tracker.toDetailDTO());
    }

    @PreDestroy
    public void shutdown() {
        scheduler.shutdownNow();
    }

}
