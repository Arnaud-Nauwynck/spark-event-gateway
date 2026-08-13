package fr.an.spark.gateway.k8seventpattern;

import com.fasterxml.jackson.core.type.TypeReference;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventPatternDTO;
import fr.an.spark.gateway.utils.JsonUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Reads/writes the single json file holding all {@link K8sEventPatternDTO}s. */
public class K8sEventPatternStore {

    private static final TypeReference<List<K8sEventPatternDTO>> PATTERN_LIST_TYPE = new TypeReference<>() {
    };

    private final File file;

    public K8sEventPatternStore(File file) {
        this.file = file;
        File parentDir = file.getParentFile();
        if (parentDir != null) {
            parentDir.mkdirs();
        }
    }

    public List<K8sEventPatternDTO> readAll() {
        if (!file.isFile()) {
            return new ArrayList<>();
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            List<K8sEventPatternDTO> res = JsonUtils.readJson(reader, PATTERN_LIST_TYPE);
            return (res != null) ? res : new ArrayList<>();
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read k8s event patterns file " + file, ex);
        }
    }

    public void writeAll(List<K8sEventPatternDTO> patterns) {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            JsonUtils.writeJson(writer, patterns);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to write k8s event patterns file " + file, ex);
        }
    }

}
