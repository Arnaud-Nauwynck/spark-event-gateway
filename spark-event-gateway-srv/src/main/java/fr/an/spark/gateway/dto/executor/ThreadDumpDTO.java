package fr.an.spark.gateway.dto.executor;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO mirroring one entry of Spark's {@code ThreadStackTrace}, as returned by the Spark UI REST API
 * {@code /applications/[app-id]/executors/[executor-id]/threads}.
 */
@NoArgsConstructor @AllArgsConstructor
public class ThreadDumpDTO {

    public long threadId;

    public String threadName;

    /** ex: NEW, RUNNABLE, BLOCKED, WAITING, TIMED_WAITING, TERMINATED */
    public String threadState;

    public List<ThreadMethodDTO> stackTrace;

    public Long blockedByThreadId;

    public String blockedByLock;

    public List<String> holdingLocks;

    public boolean isDaemon;

    public int priority;

    public boolean isInNative;

    public long threadCpuTimeNs;

}
