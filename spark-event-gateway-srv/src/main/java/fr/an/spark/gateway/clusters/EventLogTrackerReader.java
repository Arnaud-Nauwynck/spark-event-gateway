package fr.an.spark.gateway.clusters;

import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteFile;
import fr.an.spark.gateway.eventTrackers.SparkContextTracker;
import fr.an.spark.gateway.eventlog.model.SparkEvent;
import fr.an.spark.gateway.utils.JsonUtils;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.List;

/**
 * Reads Spark event log files one line at a time (NDJSON), parses each line into a {@link SparkEvent},
 * and dispatches it to a {@link SparkContextTracker}. Keeps track of which file (by index in the
 * ordered file list) and which line Reader is currently being consumed, so reading can be resumed
 * file by file.
 */
@Slf4j
public class EventLogTrackerReader {

    private final List<AbstractRemoteFile> files;
    private final SparkContextTracker tracker;

    private int currentFileIndex = -1;
    private BufferedReader currentFileReader;

    // -----------------------------------------------------------------------------------------------------------------

    public EventLogTrackerReader(List<AbstractRemoteFile> files, SparkContextTracker tracker) {
        this.files = files;
        this.tracker = tracker;
    }

    // -----------------------------------------------------------------------------------------------------------------

    public int getCurrentFileIndex() {
        return currentFileIndex;
    }

    public SparkContextTracker getTracker() {
        return tracker;
    }

    /**
     * Reads and dispatches all remaining events from the current file, then advances to next files,
     * until all files have been fully read.
     */
    public void readAll() throws IOException {
        while (readNextFile()) {
            // continue
        }
    }

    /**
     * Advances to the next file (if any) and reads+dispatches all its lines.
     * @return false if there was no next file (already at end).
     */
    public boolean readNextFile() throws IOException {
        if (!advanceToNextFile()) {
            return false;
        }
        String line;
        while ((line = currentFileReader.readLine()) != null) {
            dispatchLine(line);
        }
        closeCurrentFileReader();
        return true;
    }

    private boolean advanceToNextFile() throws IOException {
        closeCurrentFileReader();
        currentFileIndex++;
        if (currentFileIndex >= files.size()) {
            return false;
        }
        AbstractRemoteFile file = files.get(currentFileIndex);
        currentFileReader = new BufferedReader(new InputStreamReader(file.openInputStream()));
        return true;
    }

    private void closeCurrentFileReader() throws IOException {
        if (currentFileReader != null) {
            currentFileReader.close();
            currentFileReader = null;
        }
    }

    private void dispatchLine(String line) {
        try {
            SparkEvent event = JsonUtils.parseJson(line, SparkEvent.class);
            event.accept(tracker);
        } catch (Exception ex) {
            log.warn("Failed to parse/dispatch event line: " + line + " .. ignore, no rethrow " + ex.getMessage());
        }
    }

}
