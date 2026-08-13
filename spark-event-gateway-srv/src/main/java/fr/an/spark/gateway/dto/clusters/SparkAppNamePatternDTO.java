package fr.an.spark.gateway.dto.clusters;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

/** distinct Spark app names sharing a common "$baseName-$timestamp" pattern, detected over a scanned time window. */
@NoArgsConstructor @AllArgsConstructor
public class SparkAppNamePatternDTO {

    public String pattern;

    public List<String> names;

}
