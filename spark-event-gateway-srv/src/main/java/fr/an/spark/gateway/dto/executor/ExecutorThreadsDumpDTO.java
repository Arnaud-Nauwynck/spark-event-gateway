package fr.an.spark.gateway.dto.executor;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

/** DTO wrapping the thread dump of one Spark driver/executor, as fetched via its Spark UI REST API. */
@NoArgsConstructor @AllArgsConstructor
public class ExecutorThreadsDumpDTO {

    public String executorId;

    public List<ThreadDumpDTO> threads;

}
