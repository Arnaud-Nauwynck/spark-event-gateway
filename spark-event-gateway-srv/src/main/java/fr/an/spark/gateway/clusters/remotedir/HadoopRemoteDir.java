package fr.an.spark.gateway.clusters.remotedir;

import lombok.extern.slf4j.Slf4j;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.fs.FileStatus;
import org.apache.hadoop.fs.FileSystem;
import org.apache.hadoop.fs.Path;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link AbstractRemoteDir} backed by a Hadoop {@link FileSystem}, so the same event-log
 * reading code can be pointed at hdfs://, s3a://, or any other Hadoop-supported filesystem
 * (typically used for Spark clusters running on Kubernetes, ex: {@code K8sSparkCluster}).
 */
@Slf4j
public class HadoopRemoteDir extends AbstractRemoteDir {

    public final FileSystem fileSystem;
    public final Path hadoopPath;

    public HadoopRemoteDir(FileSystem fileSystem, Path hadoopPath) {
        super(hadoopPath.toString());
        this.fileSystem = fileSystem;
        this.hadoopPath = hadoopPath;
    }

    public static HadoopRemoteDir create(String uri, Configuration hadoopConf) {
        Path path = new Path(uri);
        try {
            FileSystem fs = path.getFileSystem(hadoopConf);
            return new HadoopRemoteDir(fs, path);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to resolve Hadoop FileSystem for " + uri, ex);
        }
    }

    @Override
    public boolean exists() {
        try {
            return fileSystem.exists(hadoopPath);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to check existence of " + hadoopPath, ex);
        }
    }

    @Override
    public void mkdirs() {
        try {
            fileSystem.mkdirs(hadoopPath);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to mkdirs " + hadoopPath, ex);
        }
    }

    @Override
    public List<String> listChildDirNames() {
        List<String> res = new ArrayList<>();
        try {
            FileStatus[] children = fileSystem.listStatus(hadoopPath);
            for (FileStatus child : children) {
                if (child.isDirectory()) {
                    res.add(child.getPath().getName());
                }
            }
        } catch (IOException ex) {
            log.warn("Failed to list child dirs of " + hadoopPath + " .. return empty list, no rethrow " + ex.getMessage());
        }
        return res;
    }

    @Override
    public List<AbstractRemoteFile> listFiles() {
        List<AbstractRemoteFile> res = new ArrayList<>();
        try {
            FileStatus[] children = fileSystem.listStatus(hadoopPath);
            for (FileStatus child : children) {
                if (child.isFile()) {
                    res.add(new HadoopRemoteFile(fileSystem, child));
                }
            }
        } catch (IOException ex) {
            log.warn("Failed to list files of " + hadoopPath + " .. return empty list, no rethrow " + ex.getMessage());
        }
        return res;
    }

    @Override
    public HadoopRemoteDir child(String childDirName) {
        return new HadoopRemoteDir(fileSystem, new Path(hadoopPath, childDirName));
    }

    @Override
    public OutputStream openOutputStream(String fileName) throws IOException {
        return fileSystem.create(new Path(hadoopPath, fileName));
    }

    @Override
    public OutputStream openOutputStreamAppend(String fileName) throws IOException {
        Path filePath = new Path(hadoopPath, fileName);
        if (fileSystem.exists(filePath)) {
            return fileSystem.append(filePath);
        }
        return fileSystem.create(filePath);
    }
}
