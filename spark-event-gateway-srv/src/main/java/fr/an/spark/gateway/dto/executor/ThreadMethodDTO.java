package fr.an.spark.gateway.dto.executor;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/** DTO for one stack frame of a {@link ThreadDumpDTO}'s stack trace. */
@NoArgsConstructor @AllArgsConstructor
public class ThreadMethodDTO {

    public String className;

    public String methodName;

    public String fileName;

    public int lineNumber;

    public boolean nativeMethod;

}
