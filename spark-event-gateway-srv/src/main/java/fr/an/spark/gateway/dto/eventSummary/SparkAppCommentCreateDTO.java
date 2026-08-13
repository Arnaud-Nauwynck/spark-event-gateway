package fr.an.spark.gateway.dto.eventSummary;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@NoArgsConstructor @AllArgsConstructor
public class SparkAppCommentCreateDTO {

    public String text;

    public String category;

    public SparkAppCommentSeverity severity;

    public String author;

}
