package fr.an.spark.gateway.dto.threadclassification;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@NoArgsConstructor @AllArgsConstructor
public class ThreadDumpClassificationCreateDTO {

    public String name;

    public String threadNameRegex;

    public String stackTraceRegex;

    public String comment;

    public boolean idle;

}
