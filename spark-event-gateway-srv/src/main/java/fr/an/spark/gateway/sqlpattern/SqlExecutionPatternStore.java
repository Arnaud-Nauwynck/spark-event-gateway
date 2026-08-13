package fr.an.spark.gateway.sqlpattern;

import com.fasterxml.jackson.core.type.TypeReference;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternDTO;
import fr.an.spark.gateway.utils.JsonUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Reads/writes the single json file holding all {@link SqlExecutionPatternDTO}s. */
public class SqlExecutionPatternStore {

    private static final TypeReference<List<SqlExecutionPatternDTO>> PATTERN_LIST_TYPE = new TypeReference<>() {
    };

    private final File file;

    public SqlExecutionPatternStore(File file) {
        this.file = file;
        File parentDir = file.getParentFile();
        if (parentDir != null) {
            parentDir.mkdirs();
        }
    }

    public List<SqlExecutionPatternDTO> readAll() {
        if (!file.isFile()) {
            return new ArrayList<>();
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            List<SqlExecutionPatternDTO> res = JsonUtils.readJson(reader, PATTERN_LIST_TYPE);
            return (res != null) ? res : new ArrayList<>();
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read sql execution patterns file " + file, ex);
        }
    }

    public void writeAll(List<SqlExecutionPatternDTO> patterns) {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            JsonUtils.writeJson(writer, patterns);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to write sql execution patterns file " + file, ex);
        }
    }

}
