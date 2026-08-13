package fr.an.spark.gateway.threadclassification;

import com.fasterxml.jackson.core.type.TypeReference;
import fr.an.spark.gateway.dto.threadclassification.ThreadDumpClassificationRuleDTO;
import fr.an.spark.gateway.utils.JsonUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Reads/writes the single json file holding all {@link ThreadDumpClassificationRuleDTO}s. */
public class ThreadDumpClassificationStore {

    private static final TypeReference<List<ThreadDumpClassificationRuleDTO>> RULE_LIST_TYPE = new TypeReference<>() {
    };

    private final File file;

    public ThreadDumpClassificationStore(File file) {
        this.file = file;
        File parentDir = file.getParentFile();
        if (parentDir != null) {
            parentDir.mkdirs();
        }
    }

    public List<ThreadDumpClassificationRuleDTO> readAll() {
        if (!file.isFile()) {
            return new ArrayList<>();
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            List<ThreadDumpClassificationRuleDTO> res = JsonUtils.readJson(reader, RULE_LIST_TYPE);
            return (res != null) ? res : new ArrayList<>();
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read thread dump classification rules file " + file, ex);
        }
    }

    public void writeAll(List<ThreadDumpClassificationRuleDTO> rules) {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            JsonUtils.writeJson(writer, rules);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to write thread dump classification rules file " + file, ex);
        }
    }

}
