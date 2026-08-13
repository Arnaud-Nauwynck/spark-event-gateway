package fr.an.spark.gateway.dto.flamegraph;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@NoArgsConstructor @AllArgsConstructor
public class FlameGraphSummaryDTO {

    public String name;

    public String clusterName;

    public String sparkAppName;

    public long pollIntervalMillis;

    public FlameGraphStatus status;

    public long sampleCount;

    public long executorsTotalCount;

    public long driverTotalCount;

    public long createdAtEpochMillis;

    public long lastPolledAtEpochMillis;

    public String lastErrorMessage;

}
