package fr.an.spark.gateway.clusters.k8s;

import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteDir;
import fr.an.spark.gateway.clusters.remotedir.AbstractRemoteFile;
import fr.an.spark.gateway.dto.eventSummary.SparkAppSummaryDTO;
import fr.an.spark.gateway.eventSummary.SparkAppSummaryBuilder;
import fr.an.spark.gateway.utils.LsUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads/writes {@link SparkAppSummaryDTO} json files in a day-partitioned layout under a
 * writable {@link AbstractRemoteDir}: {@code $dir/$yyyy-MM-dd/$sparkApplicationId.json}.
 * Stateless: the caller (ex: {@code K8sSparkCluster}, {@code K8sSparkClusterApp}) owns the
 * root {@code summaryOutputDir} (already scoped to one cluster).
 */
public class K8sSparkAppSummaryStore {

    private static final DateTimeFormatter DAY_DIR_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private K8sSparkAppSummaryStore() {
    }

    public static String dayDirName(LocalDate day) {
        return DAY_DIR_FORMAT.format(day);
    }

    private static String fileName(String sparkApplicationId) {
        return sparkApplicationId + ".json";
    }

    public static boolean exists(AbstractRemoteDir summaryOutputDir, LocalDate day, String sparkApplicationId) {
        return findFile(summaryOutputDir, day, sparkApplicationId) != null;
    }

    private static AbstractRemoteFile findFile(AbstractRemoteDir summaryOutputDir, LocalDate day, String sparkApplicationId) {
        AbstractRemoteDir dayDir = summaryOutputDir.child(dayDirName(day));
        if (!dayDir.exists()) {
            return null;
        }
        String fileName = fileName(sparkApplicationId);
        return LsUtils.findFirst(dayDir.listFiles(), f -> f.fileName.equals(fileName));
    }

    public static SparkAppSummaryDTO read(AbstractRemoteDir summaryOutputDir, LocalDate day, String sparkApplicationId) {
        AbstractRemoteFile file = findFile(summaryOutputDir, day, sparkApplicationId);
        if (file == null) {
            return null;
        }
        return readFile(file);
    }

    private static SparkAppSummaryDTO readFile(AbstractRemoteFile file) {
        try (var reader = new BufferedReader(new InputStreamReader(file.openInputStream()))) {
            return SparkAppSummaryBuilder.readJson(reader);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read persisted spark app summary file " + file.fileName, ex);
        }
    }

    public static void write(AbstractRemoteDir summaryOutputDir, LocalDate day, String sparkApplicationId, SparkAppSummaryDTO summary) {
        AbstractRemoteDir dayDir = summaryOutputDir.child(dayDirName(day));
        dayDir.mkdirs();
        try (var writer = new BufferedWriter(new OutputStreamWriter(dayDir.openOutputStream(fileName(sparkApplicationId))))) {
            SparkAppSummaryBuilder.writeJson(writer, summary);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to write persisted spark app summary file for " + sparkApplicationId, ex);
        }
    }

    public static List<SparkAppSummaryDTO> listDay(AbstractRemoteDir summaryOutputDir, LocalDate day) {
        AbstractRemoteDir dayDir = summaryOutputDir.child(dayDirName(day));
        if (!dayDir.exists()) {
            return List.of();
        }
        List<SparkAppSummaryDTO> res = new ArrayList<>();
        for (AbstractRemoteFile file : dayDir.listFiles()) {
            if (!file.fileName.endsWith(".json")) {
                continue;
            }
            res.add(readFile(file));
        }
        return res;
    }

}
