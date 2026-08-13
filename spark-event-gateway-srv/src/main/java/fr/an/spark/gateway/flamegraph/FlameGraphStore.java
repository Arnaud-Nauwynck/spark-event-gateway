package fr.an.spark.gateway.flamegraph;

import fr.an.spark.gateway.dto.flamegraph.FlameGraphDetailDTO;
import fr.an.spark.gateway.utils.JsonUtils;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Reads/writes one JSON file per {@link FlameGraphTracker}, under a flat, writable local directory. */
@Slf4j
public class FlameGraphStore {

    private final File baseDir;

    public FlameGraphStore(File baseDir) {
        this.baseDir = baseDir;
        this.baseDir.mkdirs();
    }

    private File fileFor(String name) {
        return new File(baseDir, name + ".json");
    }

    public boolean exists(String name) {
        return fileFor(name).isFile();
    }

    public void write(FlameGraphDetailDTO detail) {
        File file = fileFor(detail.summary.name);
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            JsonUtils.writeJson(writer, detail);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to write flame graph file for " + detail.summary.name, ex);
        }
    }

    public FlameGraphDetailDTO read(String name) {
        File file = fileFor(name);
        if (!file.isFile()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            return JsonUtils.readJson(reader, FlameGraphDetailDTO.class);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read flame graph file for " + name, ex);
        }
    }

    public List<String> listNames() {
        File[] files = baseDir.listFiles((dir, fileName) -> fileName.endsWith(".json"));
        List<String> res = new ArrayList<>();
        if (files != null) {
            for (File file : files) {
                String fileName = file.getName();
                res.add(fileName.substring(0, fileName.length() - ".json".length()));
            }
        }
        return res;
    }

    public void delete(String name) {
        File file = fileFor(name);
        if (file.isFile() && !file.delete()) {
            log.warn("Failed to delete flame graph file {}", file);
        }
    }

}
