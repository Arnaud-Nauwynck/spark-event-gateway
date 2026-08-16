package fr.an.spark.gateway.eventSummary;

import com.fasterxml.jackson.core.JsonProcessingException;
import fr.an.spark.gateway.dto.eventSummary.*;
import fr.an.spark.gateway.dto.eventSummary.SparkEventSummaryDTO.*;
import fr.an.spark.gateway.eventTrackers.SparkContextTracker;
import fr.an.spark.gateway.service.SparkEventsReader;
import fr.an.spark.gateway.templates.TemplateDictionariesEntriesDTOBuilder;
import fr.an.spark.gateway.templates.TemplateDictionariesRegistry;
import fr.an.spark.gateway.utils.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.val;

import java.io.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Consumer;

public class SparkAppSummaryBuilder {

    protected final String clusterName;
    protected final String sparkAppName;

    protected final TopEventSummariesRetainPolicy topEventSummariesRetainPolicy;

    protected OutputStream summaryEventOutputStream;

    protected int eventNum;

    protected SparkContextTracker sparkContextTracker;

    protected TemplateDictionariesRegistry dictionariesRegistry = new TemplateDictionariesRegistry();

    protected LongestEventSummariesRetainBuilder longestEventSummariesRetainBuilder;

    /** set by callers (ex: incremental poller) right before buildSnapshot(), to stamp resume position onto the DTO. */
    public String lastReadFileName;
    public long lastReadFileLength;



    // TODO @Deprecated..
    public SparkApplicationStartEventSummaryDTO applicationStart;
    public SparkApplicationEndEventSummaryDTO applicationEnd;
    public SparkLogStartEventSummaryDTO logStart;
    public SparkResourceProfileAddedEventSummaryDTO resourceProfileAdded;
    public SparkEnvironmentUpdateEventSummaryDTO envUpdate;


    // -----------------------------------------------------------------------------------------------------------------

    public SparkAppSummaryBuilder(
            String clusterName, String sparkAppName,
            TopEventSummariesRetainPolicy topEventSummariesRetainPolicy,
            OutputStream summaryEventOutputStream
    ) {
        this.clusterName = clusterName;
        this.sparkAppName = sparkAppName;
        this.topEventSummariesRetainPolicy = topEventSummariesRetainPolicy;
        this.summaryEventOutputStream = summaryEventOutputStream;
        this.longestEventSummariesRetainBuilder = new LongestEventSummariesRetainBuilder(
                topEventSummariesRetainPolicy.longestNSqlExecSummaries,
                topEventSummariesRetainPolicy.longestNTopLevelJobExecSummaries,
                topEventSummariesRetainPolicy.retainNRepeatedCallSite,
                topEventSummariesRetainPolicy.retainNExecsPerRepeatedCallSite);
        var jsonWriter = JsonUtils.jsonWriter;

        Consumer<SparkEventSummaryDTO> summaryConsumer = eventSummary -> {
            addEventSummaryToAppSummary(eventSummary);

            if (summaryEventOutputStream != null) {
                byte[] eventSummaryLine;
                try {
                    eventSummaryLine = jsonWriter.writeValueAsBytes(eventSummary);
                } catch (JsonProcessingException e) {
                    throw new RuntimeException(e);
                }
                try {
                    summaryEventOutputStream.write(eventSummaryLine);
                    summaryEventOutputStream.write('\n');
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        };
        var summaryCallback = new SummaryBuilderSparkEventTrackerCallback(dictionariesRegistry, summaryConsumer, topEventSummariesRetainPolicy);
        this.sparkContextTracker = new SparkContextTracker(null, null, summaryCallback);
        summaryCallback.init(sparkContextTracker);
    }

    public static SparkAppSummaryDTO readJson(Reader reader) {
        return JsonUtils.readJson(reader, SparkAppSummaryDTO.class);
    }

    public static void writeJson(Writer writer, SparkAppSummaryDTO src) {
        JsonUtils.writeJson(writer, src);
    }

    public SparkContextTracker getSparkContextTracker() {
        return sparkContextTracker;
    }


    public void addEventSummaryToAppSummary(
            SparkEventSummaryDTO eventSummary
    ) {
        boolean isSpecialStartEvent = false;
        if (eventSummary instanceof SparkApplicationStartEventSummaryDTO event2) {
            this.applicationStart = event2;
            isSpecialStartEvent = true;
        } else if (eventSummary instanceof SparkApplicationEndEventSummaryDTO event2) {
            this.applicationEnd = event2;
            isSpecialStartEvent = true;
        } else if (eventSummary instanceof SparkLogStartEventSummaryDTO event2) {
            this.logStart = event2;
            isSpecialStartEvent = true;
        } else if (eventSummary instanceof SparkResourceProfileAddedEventSummaryDTO event2) {
            this.resourceProfileAdded = event2;
            isSpecialStartEvent = true;
        } else if (eventSummary instanceof SparkEnvironmentUpdateEventSummaryDTO event2) {
            this.envUpdate = event2;
            isSpecialStartEvent = true;
        }

        if (eventSummary instanceof SparkSQLExecutionEventSummaryDTO sqlExec) {
            longestEventSummariesRetainBuilder.addSqlExec(sqlExec);
        } else if (eventSummary instanceof SparkTopLevelJobExecEventSummaryDTO jobExec) {
            longestEventSummariesRetainBuilder.addJobExec(jobExec);
        }

    }

    public void readSparkEvents(BufferedReader lineReader) throws IOException {
        for(; ; eventNum++) {
            var line = lineReader.readLine();
            if (line == null) {
                break;
            }
            var sparkEvent = SparkEventsReader.readEvent(line, eventNum);
            if (sparkEvent != null) {
                sparkEvent.accept(sparkContextTracker);

                if (sparkEvent._isApplicationEndEvent()) {
                    // done reading events
                    break;
                }
            }
        }
    }


    public SparkAppSummaryDTO build() {
        var res = buildSnapshot();
        close();
        return res;
    }

    /** Closes the underlying summaryEventOutputStream, if any. Call once, when no more polling will occur. */
    public void close() {
        if (summaryEventOutputStream != null) {
            try {
                summaryEventOutputStream.close();
            } catch (Exception ex) {
                throw new RuntimeException("Failed to close summaryEventOutputStream", ex);
            }
            this.summaryEventOutputStream = null;
        }
    }

    /**
     * Assembles a fresh {@link SparkAppSummaryDTO} snapshot from everything dispatched so far,
     * WITHOUT closing the output stream - safe to call repeatedly (ex: once per poll) while more
     * events are still expected.
     */
    public SparkAppSummaryDTO buildSnapshot() {
        var longestSqlExecs = longestEventSummariesRetainBuilder.longestSqlExecs();
        var longestTopLevelJobExecs = longestEventSummariesRetainBuilder.longestTopLevelJobs();

        var repeatedLongestSqlExecsPerCallSites = longestEventSummariesRetainBuilder.toRepeatedLongestSqlExecsPerCallSites();
        var repeatedLongestTopLevelJobExecsPerCallSites = longestEventSummariesRetainBuilder.toRepeatedLongestTopLevelJobExecsPerCallSites();

        var eventToDictionariesVisitor = new InnerRegisterTemplateEntriesEventSummaryVisitor(dictionariesRegistry);
        eventToDictionariesVisitor.registerEntriesForEvents(longestSqlExecs);
        eventToDictionariesVisitor.registerEntriesForEvents(longestTopLevelJobExecs);
        for(var e : repeatedLongestSqlExecsPerCallSites) {
            eventToDictionariesVisitor.registerEntriesForEvents(e.topSqlExecs);
        }
        for(var e : repeatedLongestTopLevelJobExecsPerCallSites) {
            eventToDictionariesVisitor.registerEntriesForEvents(e.topJobsExecs);
        }

        var templateDictionariesEntries = eventToDictionariesVisitor.toResultDictionariesEntriesDTO();

        return new SparkAppSummaryDTO(clusterName, sparkAppName, //
                sparkContextTracker.toSparkAppConfigDTO(), //
                sparkContextTracker.toAppMetricsDTO(), //
                sparkContextTracker.toExecutorSummaries(), //
                lastReadFileName, lastReadFileLength, 0L, //
                applicationStart, applicationEnd, logStart, resourceProfileAdded, envUpdate, //
                longestSqlExecs, //
                longestTopLevelJobExecs, //
                repeatedLongestSqlExecsPerCallSites, //
                repeatedLongestTopLevelJobExecsPerCallSites, //
                templateDictionariesEntries, //
                null, //
                new ArrayList<>()
                );
    }

    @RequiredArgsConstructor
    protected static class InnerRegisterTemplateEntriesEventSummaryVisitor extends DefaultSparkEventSummaryVisitor {
        private final TemplateDictionariesEntriesDTOBuilder resBuilder;

        public InnerRegisterTemplateEntriesEventSummaryVisitor(TemplateDictionariesRegistry dics) {
            this.resBuilder = new TemplateDictionariesEntriesDTOBuilder(dics);
        }

        public void registerEntriesForEvents(Collection<? extends SparkEventSummaryDTO> events) {
            if (events != null) {
                for (var event : events) {
                    event.accept(this);
                }
            }
        }

        public TemplateDictionariesEntriesDTO toResultDictionariesEntriesDTO() {
            return resBuilder.toTemplateDictionariesEntriesDTO();
        }

        @Override
        public void onSQLExec(SparkSQLExecutionEventSummaryDTO event) {
            resBuilder.addEntriesForCallSite(event.callSiteTemplated);
            resBuilder.addEntriesForPlan(event.physicalPlanDescriptionTemplateId);
        }

        @Override
        public void onTopLevelJobExec(SparkTopLevelJobExecEventSummaryDTO event) {
            resBuilder.addEntriesForCallSite(event.callSiteTemplated);
        }

    }

}
