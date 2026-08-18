package fr.an.spark.gateway.service;

import fr.an.spark.gateway.eventlog.model.SparkEvent.SparkListenerTaskEnd;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class SparkEventsReaderTest {

    @Test
    public void testReadEvent_taskEnd_withUpdatedBlockStatuses() {
        // Given a TaskEnd event line with "Updated Blocks"/"Value" entries whose "Status" is a nested object
        // (Storage Level / Memory Size / Disk Size), not a plain string
        String line = "{\"Event\":\"SparkListenerTaskEnd\",\"Stage ID\":32,\"Stage Attempt ID\":0,\"Task Type\":\"ResultTask\","
                + "\"Task End Reason\":{\"Reason\":\"Success\"},"
                + "\"Task Info\":{\"Task ID\":1084,\"Index\":3,\"Attempt\":0,\"Launch Time\":1499523192432,"
                + "\"Executor ID\":\"30\",\"Host\":\"172.31.36.187\",\"Locality\":\"PROCESS_LOCAL\",\"Speculative\":false,"
                + "\"Getting Result Time\":0,\"Finish Time\":1499523192641,\"Failed\":false,\"Accumulables\":[]},"
                + "\"Task Metrics\":{\"Executor Deserialize Time\":46,\"Executor Run Time\":143,\"Result Size\":1762,"
                + "\"JVM GC Time\":0,\"Result Serialization Time\":0,\"Memory Bytes Spilled\":0,\"Disk Bytes Spilled\":0,"
                + "\"Shuffle Read Metrics\":{\"Remote Blocks Fetched\":0,\"Local Blocks Fetched\":0,\"Fetch Wait Time\":0,"
                + "\"Remote Bytes Read\":0,\"Local Bytes Read\":0,\"Total Records Read\":0},"
                + "\"Shuffle Write Metrics\":{\"Shuffle Bytes Written\":0,\"Shuffle Write Time\":0,\"Shuffle Records Written\":0},"
                + "\"Input Metrics\":{\"Bytes Read\":61250016,\"Records Read\":312500},"
                + "\"Output Metrics\":{\"Bytes Written\":0,\"Records Written\":0},"
                + "\"Updated Blocks\":[{\"Block ID\":\"broadcast_47_piece0\",\"Status\":{\"Storage Level\":"
                + "{\"Use Disk\":false,\"Use Memory\":true,\"Deserialized\":false,\"Replication\":1},"
                + "\"Memory Size\":2275,\"Disk Size\":0}}]}}";

        var event = SparkEventsReader.readEvent(line, 2357);

        assertThat(event).isInstanceOf(SparkListenerTaskEnd.class);
        var taskEnd = (SparkListenerTaskEnd) event;
        assertThat(taskEnd.taskMetrics.updatedBlockStatuses).hasSize(1);
        var blockStatus = taskEnd.taskMetrics.updatedBlockStatuses.get(0);
        assertThat(blockStatus.blockId).isEqualTo("broadcast_47_piece0");
        assertThat(blockStatus.status.memSize).isEqualTo(2275);
        assertThat(blockStatus.status.diskSize).isEqualTo(0);
        assertThat(blockStatus.status.storageLevel.useMemory).isTrue();
    }
}
