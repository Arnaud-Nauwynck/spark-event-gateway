package fr.an.spark.gateway.clusters.localdir;

import fr.an.spark.gateway.clusters.SparkCluster;
import fr.an.spark.gateway.clusters.SparkClusterApp;
import fr.an.spark.gateway.clusters.SparkClusterAppKey;
import fr.an.spark.gateway.clusters.SparkEventFileSummary;
import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteFile;
import fr.an.spark.gateway.clusters.remotedir.LocalRemoteDir;
import fr.an.spark.gateway.dto.eventSummary.SparkAppSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO;
import fr.an.spark.gateway.dto.eventSummary.TopEventSummariesRetainPolicy;
import fr.an.spark.gateway.eventSummary.SparkAppSummaryBuilder;
import fr.an.spark.gateway.eventlog.model.SparkEvent;
import fr.an.spark.gateway.utils.JsonUtils;
import fr.an.spark.gateway.utils.LsUtils;
import fr.an.spark.gateway.utils.MapUtils;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Queue;

/**
 * {@link SparkClusterApp} implementation for a Spark app whose event logs live in a local
 * directory. All Dir/File reading is delegated to {@link LocalRemoteDir} / the
 * {@link AbstractRemoteFile} it returns (currently {@code LocalRemoteFile}), rather than
 * using java.io.File directly.
 */
@Slf4j
public class LocalSparkApp extends SparkClusterApp {

    private static final String SPARK_APP_SUMMARY_SUFFIX = "-sparkapp-summary.json";
    private static final String SPARK_EVENT_SUMMARIES_SUFFIX = "-sparkevent-summaries.json";

    private final LocalRemoteDir appDir;

    /**
     * pid of the local Spark driver process that produced/owns this app's event logs, if known.
     * Not used yet, reserved for future features (ex: checking liveness, attaching a debugger, ...).
     */
    private final Long driverProcessId;

    // -----------------------------------------------------------------------------------------------------------------

    public LocalSparkApp(SparkCluster cluster, String appName, LocalRemoteDir appDir) {
        this(cluster, appName, appDir, null);
    }

    public LocalSparkApp(SparkCluster cluster, String appName, LocalRemoteDir appDir, Long driverProcessId) {
        super(cluster, new SparkClusterAppKey(cluster.clusterName, appName));
        this.appDir = appDir;
        this.driverProcessId = driverProcessId;
    }

    // -----------------------------------------------------------------------------------------------------------------

    public Long getDriverProcessId() {
        return driverProcessId;
    }

    private List<AbstractRemoteFile> listEventFiles() {
        List<AbstractRemoteFile> files = appDir.listFiles();
        return LsUtils.filter(files, f -> SparkEventFileSummary.matchesFileName(f.fileName));
    }

    private AbstractRemoteFile findFile(String fileName) {
        return LsUtils.findFirst(appDir.listFiles(), f -> f.fileName.equals(fileName));
    }

    @Override
    public List<SparkEventSummaryDTO> listSparkEventSummaryDTOs(int from, int limit) {
        AbstractRemoteFile eventSummariesFile = findFile(appName + SPARK_EVENT_SUMMARIES_SUFFIX);
        if (eventSummariesFile == null) {
            throw new IllegalStateException("event summaries file not found for app: " + appKey);
        }
        List<SparkEventSummaryDTO> res = new ArrayList<>(limit);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(eventSummariesFile.openInputStream()))) {
            // skip 'from' lines
            for (int i = 0; i < from; i++) {
                String line = reader.readLine();
                if (line == null) {
                    return res; // eof
                }
            }
            // read 'limit' lines
            for (int i = 0; i < limit; i++) {
                String line = reader.readLine();
                if (line == null) {
                    return res; // eof
                }
                try {
                    SparkEventSummaryDTO eventSummary = JsonUtils.parseJson(line, SparkEventSummaryDTO.class);
                    res.add(eventSummary);
                } catch (Exception ex) {
                    log.warn("Failed to parse event summary line: " + line + " .. ignore, no rethrow " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read event summaries file for " + appKey, ex);
        }
        return res;
    }

    @Override
    public SparkAppSummaryDTO buildAppSummaryDTO() {
        AbstractRemoteFile summaryFile = findFile(appName + SPARK_APP_SUMMARY_SUFFIX);
        if (summaryFile != null) {
            // load from summary file
            return readSparkAppSummaryFile(summaryFile);
        } else {
            // need parse first few events + write events summaries file...
            SparkAppSummaryDTO res = readSparkEventsAndWriteEventSummaries();
            // also write app summary file
            writeSparkAppSummaryFile(res);
            return res;
        }
    }

    protected SparkAppSummaryDTO readSparkAppSummaryFile(AbstractRemoteFile summaryFile) {
        try (var reader = new BufferedReader(new InputStreamReader(summaryFile.openInputStream()))) {
            return SparkAppSummaryBuilder.readJson(reader);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read summary event log for " + appKey, ex);
        }
    }

    @Override
    protected void persistAppSummary(SparkAppSummaryDTO summary) {
        writeSparkAppSummaryFile(summary);
    }

    protected void writeSparkAppSummaryFile(SparkAppSummaryDTO appSummary) {
        try (var writer = new BufferedWriter(new OutputStreamWriter(appDir.openOutputStream(appName + SPARK_APP_SUMMARY_SUFFIX)))) {
            SparkAppSummaryBuilder.writeJson(writer, appSummary);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to write summary event log for " + appKey, ex);
        }
    }

    protected SparkAppSummaryDTO readSparkEventsAndWriteEventSummaries() {
        try (var eventSummariesOutputStream = new BufferedOutputStream(appDir.openOutputStream(appName + SPARK_EVENT_SUMMARIES_SUFFIX))) {
            var topRetainPolicy = new TopEventSummariesRetainPolicy(cluster.getTopEventSummariesRetainPolicy());
            var appSummaryBuilder = new SparkAppSummaryBuilder(clusterName, appName,
                    topRetainPolicy,
                    eventSummariesOutputStream);

            List<AbstractRemoteFile> eventFiles = listEventFiles();
            List<SparkEventFileSummary> fileSummaries = LsUtils.map(eventFiles, f -> SparkEventFileSummary.parseFileName(f.fileName));
            Map<Integer, SparkEventFileSummary> fileSummariesByNum = MapUtils.toMap(fileSummaries, fs -> fs.fileNum);

            for (int fileNum = 1; ; fileNum++) {
                SparkEventFileSummary fileSummary = fileSummariesByNum.get(fileNum);
                if (fileSummary == null) {
                    // no more "events_*_spark-*" file
                    break;
                }
                AbstractRemoteFile file = findFile(fileSummary.fileName);
                try (InputStream fileStream = file.openInputStream()) {
                    var lineReader = fileSummary.streamToLineReader(fileStream);

                    // *** The Biggy ***
                    appSummaryBuilder.readSparkEvents(lineReader);

                } catch (IOException ex) {
                    throw new RuntimeException("Failed to read " + fileSummary.fileName, ex);
                }
            }

            return appSummaryBuilder.build();
        } catch (IOException ex) {
            throw new RuntimeException("Failed to write summary event log for " + appKey, ex);
        }
    }

    @Override
    public Iterator<SparkEvent> getSparkEventsIterator() {
        return new InnerSparkEventsIterator();
    }

    protected class InnerSparkEventsIterator implements Iterator<SparkEvent> {

        private final Queue<AbstractRemoteFile> pendingFiles;
        private BufferedReader currentFileReader;
        private String nextLine;

        public InnerSparkEventsIterator() {
            List<AbstractRemoteFile> sortedFiles = LsUtils.sortBy(listEventFiles(), f -> f.fileName);
            this.pendingFiles = new LinkedList<>(sortedFiles);
            this.currentFileReader = null;
            this.nextLine = null;
            advance();
        }

        private void advance() {
            try {
                while (true) {
                    if (currentFileReader == null) {
                        AbstractRemoteFile nextFile = pendingFiles.poll();
                        if (nextFile == null) {
                            nextLine = null;
                            return; // no more files
                        }
                        currentFileReader = new BufferedReader(new InputStreamReader(nextFile.openInputStream()));
                    }
                    nextLine = currentFileReader.readLine();
                    if (nextLine != null) {
                        return; // got a line
                    } else {
                        currentFileReader.close();
                        currentFileReader = null; // move to next file
                    }
                }
            } catch (IOException ex) {
                throw new RuntimeException("Failed to read spark events", ex);
            }
        }

        @Override
        public boolean hasNext() {
            return nextLine != null;
        }

        @Override
        public SparkEvent next() {
            if (nextLine == null) {
                throw new NoSuchElementException();
            }
            SparkEvent event = JsonUtils.parseJson(nextLine, SparkEvent.class);
            advance();
            return event;
        }
    }

}
