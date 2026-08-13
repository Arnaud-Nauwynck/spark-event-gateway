package fr.an.spark.gateway.clusters.localdir;

import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClusterApp;
import fr.an.spark.gateway.clusters.SparkClusterAppKey;
import fr.an.spark.gateway.clusters.remotedir.LocalRemoteDir;
import fr.an.spark.gateway.config.SparkEventAppConfigurationProperties.SparkClusterConfProperties;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.*;

/**
 *
 */
@Slf4j
public class LocalSparkCluster extends SparkCluster {

    protected final LocalRemoteDir sourceLocalDir;
    protected final LocalRemoteDir destSummaryLocalDir;

    protected final Object appListLock = new Object();

    // @GuardedBy("appListLock")
    protected final Map<SparkClusterAppKey, SparkClusterApp> _cachedApps = new LinkedHashMap<>();

    // @GuardedBy("appListLock")
    protected long lastScanAppListsTime;

    // @GuardedBy("appListLock")
    protected long maxCachedAppsAgeMillis = 60_000;

    // -----------------------------------------------------------------------------------------------------------------

    public LocalSparkCluster(SparkClusterConfProperties src) {
        super(src);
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

    @Override
    public List<SparkClusterApp> listApps() {
        long now = System.currentTimeMillis();
        synchronized (appListLock) {
            if (lastScanAppListsTime == 0 || (now - lastScanAppListsTime) > maxCachedAppsAgeMillis) {
                // rescan list of spark app names
                List<String> appDirNames = sourceLocalDir.listChildDirNames();

                Set<SparkClusterAppKey> remainAppKeys = new HashSet<>(_cachedApps.keySet());
                for (String sparkAppName : appDirNames) {
                    var appKey = new SparkClusterAppKey(clusterName, sparkAppName);
                    remainAppKeys.remove(appKey);
                    var app = _cachedApps.computeIfAbsent(appKey,
                            k -> new LocalSparkApp(this, sparkAppName, sourceLocalDir.child(sparkAppName)));
                    app.toAppSummaryDTO(); // eager load
                }

                // maybe remove cachedApp that are no longer present
                if (!remainAppKeys.isEmpty()) {
                    for (var remainAppKey : remainAppKeys) {
                        _cachedApps.remove(remainAppKey);
                    }
                }
                this.lastScanAppListsTime = now;
            }
            return new ArrayList<>(_cachedApps.values());
        }
    }

}
