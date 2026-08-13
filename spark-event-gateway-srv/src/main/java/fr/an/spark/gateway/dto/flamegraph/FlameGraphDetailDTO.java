package fr.an.spark.gateway.dto.flamegraph;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@NoArgsConstructor @AllArgsConstructor
public class FlameGraphDetailDTO {

    public FlameGraphSummaryDTO summary;

    public FlameGraphNodeDTO root;

}
