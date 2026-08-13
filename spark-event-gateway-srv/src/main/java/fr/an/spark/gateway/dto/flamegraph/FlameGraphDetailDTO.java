package fr.an.spark.gateway.dto.flamegraph;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@NoArgsConstructor @AllArgsConstructor
public class FlameGraphDetailDTO {

    public FlameGraphSummaryDTO summary;

    /** merged flame graph tree over all non-driver executors' thread dumps. */
    public FlameGraphNodeDTO executorsRoot;

    /** merged flame graph tree over the driver's own thread dumps, kept separate from executors. */
    public FlameGraphNodeDTO driverRoot;

}
