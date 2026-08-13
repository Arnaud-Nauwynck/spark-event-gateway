package fr.an.spark.gateway.dto.flamegraph;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@NoArgsConstructor @AllArgsConstructor
public class FlameGraphCreateDTO {

    public String name;

    public String clusterName;

    public String sparkAppName;

    /** polling period, in milliseconds. */
    public long pollIntervalMillis;

}
