package fr.an.spark.gateway.dto.sqlpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@NoArgsConstructor @AllArgsConstructor
public class SqlExecutionPatternCreateDTO {

    public String name;

    public String comment;

    public String sparkAppNamePattern;

    public String callSiteShortRegex;

    public String callSiteLongRegex;

    public Integer estimatedIndexInSparkApp;

    public Boolean estimatedIsRepeated;

    public Double estimatedCountPerDay;

    public Long estimatedMinDurationMillis;
    public Long estimatedMaxDurationMillis;
    public Long estimatedAvgDurationMillis;

    public Long estimatedMinShuffleReadBytes;
    public Long estimatedMaxShuffleReadBytes;
    public Long estimatedAvgShuffleReadBytes;

    public Long estimatedMinShuffleWriteBytes;
    public Long estimatedMaxShuffleWriteBytes;
    public Long estimatedAvgShuffleWriteBytes;

}
