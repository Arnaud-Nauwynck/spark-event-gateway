package fr.an.spark.gateway.clusters;

import fr.an.spark.gateway.utils.ObjUtils;
import jakarta.annotation.Nullable;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.Objects;

@EqualsAndHashCode
public class SparkClusterAppKey implements Comparable<SparkClusterAppKey> {

    public final String clusterName;

    public final String appName;

    @Nullable
    public final LocalDateTime creationTime;

    public final int attemptNumber;

    public SparkClusterAppKey(String clusterName, String appName) {
        this(clusterName, appName, null, 1);
    }

    public SparkClusterAppKey(String clusterName, String appName,
                              @Nullable LocalDateTime creationTime, int attemptNumber) {
        this.clusterName = Objects.requireNonNull(clusterName);
        this.appName = Objects.requireNonNull(appName);
        this.creationTime = creationTime;
        this.attemptNumber = attemptNumber;
    }

    @Override
    public String toString() {
        return clusterName + "/" + appName
                + ((creationTime != null)? "@" + creationTime : "")
                + ((attemptNumber != 1)? "#" + attemptNumber : "")
                ;
    }

    @Override
    public int compareTo(SparkClusterAppKey other) {
        int cmp = this.clusterName.compareTo(other.clusterName);
        if (cmp != 0) {
            return cmp;
        }
        cmp = this.appName.compareTo(other.appName);
        if (cmp != 0) {
            return cmp;
        }
        cmp = ObjUtils.compareNullable(this.creationTime, other.creationTime);
        if (cmp != 0) {
            return cmp;
        }
        return Integer.compare(this.attemptNumber, other.attemptNumber);
    }

}
