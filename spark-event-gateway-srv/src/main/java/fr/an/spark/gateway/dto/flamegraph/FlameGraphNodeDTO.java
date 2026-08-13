package fr.an.spark.gateway.dto.flamegraph;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

/** One frame of a merged flame graph tree: a stack-frame name, its sample count, and its callees by name. */
@NoArgsConstructor @AllArgsConstructor
public class FlameGraphNodeDTO {

    public String name;

    public long count;

    public Map<String, FlameGraphNodeDTO> children = new LinkedHashMap<>();

}
