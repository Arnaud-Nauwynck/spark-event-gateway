package fr.an.spark.gateway.clusters;

import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteFile;
import fr.an.spark.gateway.eventTrackers.SparkContextTracker;
import fr.an.spark.gateway.eventlog.model.SparkEvent;
import fr.an.spark.gateway.service.SparkEventsReader;
import fr.an.spark.gateway.utils.LsUtils;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Reads Spark event log files one line at a time (NDJSON), parses each line into a {@link SparkEvent},
 * and dispatches it to a {@link SparkContextTracker}. Keeps track of which file (by index in the
 * ordered file list) and which line Reader is currently being consumed, so reading can be resumed
 * file by file.
 *
 * <p>Also supports incremental polling ({@link #pollNewLines(List)}) of a still-growing event log:
 * reads only newly appended, newline-terminated content since the last call, by byte offset within
 * the current file, without assuming the file is "done" after one pass. Byte-offset resumption is
 * only meaningful for uncompressed/.ndjson files (what a live Spark driver actually writes); Spark's
 * compacted/compressed history files (ex: .zstd) are not expected to grow while being polled.
 */
@Slf4j
public class EventLogTrackerReader {

    private List<AbstractRemoteFile> files;
    private final SparkContextTracker tracker;

    private int currentFileIndex = -1;
    private BufferedReader currentFileReader;

    private long currentFileReadByteOffset = 0;
    private int eventNum = 0;
    private boolean sawApplicationEnd = false;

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

    public boolean hasSeenApplicationEnd() {
        return sawApplicationEnd;
    }

    /**
     * Seeds the reader's resume position to a known file+byte-offset (ex: from a persisted
     * {@code SparkAppSummaryDTO.lastReadFileName}/{@code lastReadFileLength}), instead of starting
     * from the first file. If {@code fileName} isn't found in {@code files}, falls back to starting
     * from the first file at offset 0.
     */
    public void seekTo(List<AbstractRemoteFile> files, String fileName, long byteOffset) {
        this.files = files;
        int idx = -1;
        if (fileName != null) {
            for (int i = 0; i < files.size(); i++) {
                if (files.get(i).fileName.equals(fileName)) {
                    idx = i;
                    break;
                }
            }
        }
        if (idx >= 0) {
            this.currentFileIndex = idx;
            this.currentFileReadByteOffset = byteOffset;
        } else {
            this.currentFileIndex = -1;
            this.currentFileReadByteOffset = 0;
        }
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

    private SparkEvent dispatchLine(String line) {
        var event = SparkEventsReader.readEvent(line, eventNum++);
        if (event != null) {
            event.accept(tracker);
            if (event._isApplicationEndEvent()) {
                sawApplicationEnd = true;
            }
        }
        return event;
    }

    // -----------------------------------------------------------------------------------------------------------------
    // incremental polling of a still-growing event log

    /**
     * Polls for newly appended, newline-terminated content across this reader's file list:
     * - if the current file has grown since last call, reads+dispatches only the new complete lines
     *   (an incomplete trailing line, if any, is left unread and retried on the next call);
     * - if {@code updatedFiles} has new files beyond what's been seen so far (fileNum rollover),
     *   finishes the current file (if not already fully consumed) then advances into each new file;
     * - never re-reads from the start of an already-open file.
     * Unlike {@link #readNextFile()}, this method does NOT assume a file is "done" once no more
     * complete lines are available - it may be called repeatedly on the same still-growing file.
     *
     * @param updatedFiles the current, possibly-grown list of event files for this app (caller
     *        re-lists the directory each poll and passes the fresh list in, so new fileNum files
     *        that have appeared are picked up)
     * @return true if any new line was dispatched, else false
     */
    public boolean pollNewLines(List<AbstractRemoteFile> updatedFiles) throws IOException {
        refreshFileList(updatedFiles);

        if (currentFileIndex < 0) {
            if (files.isEmpty()) {
                return false;
            }
            currentFileIndex = 0;
            currentFileReadByteOffset = 0;
        }

        boolean any = false;
        while (currentFileIndex < files.size() && !sawApplicationEnd) {
            any |= pollCurrentFileNewLines();
            if (sawApplicationEnd) {
                break;
            }
            if (currentFileIndex + 1 < files.size() && isCurrentFileFullyConsumed()) {
                currentFileIndex++;
                currentFileReadByteOffset = 0;
                continue;
            }
            break;
        }
        return any;
    }

    /** Appends genuinely-new entries (matched by filename) to the existing file list, preserving currentFileIndex. */
    private void refreshFileList(List<AbstractRemoteFile> updatedFiles) {
        if (this.files.isEmpty()) {
            this.files = updatedFiles;
            return;
        }
        var merged = new java.util.ArrayList<>(this.files);
        for (var f : updatedFiles) {
            boolean known = LsUtils.findFirst(merged, existing -> existing.fileName.equals(f.fileName)) != null;
            if (!known) {
                merged.add(f);
            }
        }
        this.files = merged;
    }

    private boolean isCurrentFileFullyConsumed() {
        AbstractRemoteFile file = files.get(currentFileIndex);
        return currentFileReadByteOffset >= file.length();
    }

    private boolean pollCurrentFileNewLines() throws IOException {
        AbstractRemoteFile file = files.get(currentFileIndex);
        long length = file.length();
        if (length <= currentFileReadByteOffset) {
            return false; // nothing new
        }
        boolean any = false;
        try (InputStream in = file.openInputStream()) {
            skipFully(in, currentFileReadByteOffset);
            var buf = new ByteArrayOutputStream();
            long consumedBytes = 0;
            int b;
            while ((b = in.read()) != -1) {
                if (b == '\n') {
                    consumedBytes += buf.size() + 1;
                    String line = buf.toString(StandardCharsets.UTF_8);
                    buf.reset();
                    dispatchLine(line);
                    any = true;
                    currentFileReadByteOffset += consumedBytes;
                    consumedBytes = 0;
                    if (sawApplicationEnd) {
                        return any;
                    }
                } else {
                    buf.write(b);
                }
            }
            // trailing partial line (no '\n' yet) is left unconsumed - retried next poll
        }
        return any;
    }

    private void skipFully(InputStream in, long n) throws IOException {
        long remaining = n;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0) {
                // fall back to reading+discarding, in case skip() under-reports (some stream impls do)
                if (in.read() < 0) {
                    break;
                }
                remaining--;
            } else {
                remaining -= skipped;
            }
        }
    }

}
