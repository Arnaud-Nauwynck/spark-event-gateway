package fr.an.spark.gateway.clusters.localdir;

import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClusterApp;
import fr.an.spark.gateway.clusters.SparkClusterAppKey;
import fr.an.spark.gateway.clusters.remotedir.LocalRemoteDir;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties.SparkClusterConfProperties;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.*;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Spark apps are discovered by periodically scanning {@code sourceLocalDir} for subdirectories
 * in the background (see {@link #startBackgroundAppScan()}), on a shared scheduler passed in by
 * {@code SparkClustersService}. {@link #listApps()} is then a plain cache read.
 */
@Slf4j
public class LocalSparkCluster extends SparkCluster {

    protected final LocalRemoteDir sourceLocalDir;
    protected final LocalRemoteDir destSummaryLocalDir;

    protected final ScheduledExecutorService pollScheduler;
    protected final long appScanIntervalMillis;
    protected final long eventLogPollIntervalMillis;
    protected final long appSummaryMinSaveIntervalMillis;

    protected final Object appListLock = new Object();

    // @GuardedBy("appListLock")
    protected final Map<SparkClusterAppKey, SparkClusterApp> _cachedApps = new LinkedHashMap<>();

    // @GuardedBy("appListLock")
    protected volatile ScheduledFuture<?> appScanScheduledFuture;

    // -----------------------------------------------------------------------------------------------------------------

    public LocalSparkCluster(SparkClusterConfProperties src,
                              ScheduledExecutorService pollScheduler,
                              long appScanIntervalMillis,
                              long eventLogPollIntervalMillis,
                              long appSummaryMinSaveIntervalMillis) {
        super(src);
        this.pollScheduler = pollScheduler;
        this.appScanIntervalMillis = appScanIntervalMillis;
        this.eventLogPollIntervalMillis = eventLogPollIntervalMillis;
        this.appSummaryMinSaveIntervalMillis = appSummaryMinSaveIntervalMillis;
        this.sourceLocalDir = new LocalRemoteDir(new File(src.getSourceLocalDir()));
        this.destSummaryLocalDir = new LocalRemoteDir(new File(src.getDestSummaryLocalDir()));

        if (! sourceLocalDir.exists()) {
            sourceLocalDir.mkdirs();
        }
        if (! destSummaryLocalDir.exists()) {
            destSummaryLocalDir.mkdirs();
        }
    }

    // -----------------------------------------------------------------------------------------------------------------

    /**
     * Idempotent. Runs one synchronous scan immediately (so {@link #listApps()} has data right
     * away), then schedules periodic background rescans on the shared {@code pollScheduler}.
     * Not a Spring {@code @PreDestroy} bean itself - cleanup happens transitively when the owning
     * {@code SparkClustersService} shuts down its shared scheduler.
     */
    public void startBackgroundAppScan() {
        synchronized (appListLock) {
            if (appScanScheduledFuture != null) {
                return; // idempotent - already started
            }
            scanForNewApps();
            appScanScheduledFuture = pollScheduler.scheduleWithFixedDelay(
                    this::scanForNewAppsSafely, appScanIntervalMillis, appScanIntervalMillis, TimeUnit.MILLISECONDS);
        }
    }

    private void scanForNewAppsSafely() {
        try {
            scanForNewApps();
        } catch (Exception ex) {
            log.warn("LocalSparkCluster {}: unexpected error during background app scan: {}", clusterName, ex.getMessage(), ex);
        }
    }

    private void scanForNewApps() {
        // rescan list of spark app names (I/O outside the lock, to keep listApps() callers' lock-wait short)
        List<String> appDirNames = sourceLocalDir.listChildDirNames();

        synchronized (appListLock) {
            Set<SparkClusterAppKey> remainAppKeys = new HashSet<>(_cachedApps.keySet());
            for (String sparkAppName : appDirNames) {
                var appKey = new SparkClusterAppKey(clusterName, sparkAppName);
                remainAppKeys.remove(appKey);
                boolean[] isNew = { false };
                var app = _cachedApps.computeIfAbsent(appKey, k -> {
                    isNew[0] = true;
                    return new LocalSparkApp(this, sparkAppName, sourceLocalDir.child(sparkAppName));
                });
                if (isNew[0]) {
                    app.toAppSummaryDTO(); // eager load
                    ((LocalSparkApp) app).startPolling(pollScheduler, eventLogPollIntervalMillis, appSummaryMinSaveIntervalMillis);
                }
            }

            // maybe remove cachedApp that are no longer present
            if (!remainAppKeys.isEmpty()) {
                for (var remainAppKey : remainAppKeys) {
                    var removedApp = _cachedApps.remove(remainAppKey);
                    if (removedApp instanceof LocalSparkApp localApp) {
                        localApp.stopPolling();
                    }
                }
            }
        }
    }

    @Override
    public List<SparkClusterApp> listApps() {
        synchronized (appListLock) {
            return new ArrayList<>(_cachedApps.values());
        }
    }

}
