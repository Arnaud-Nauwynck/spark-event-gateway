package fr.an.spark.gateway.clusters.remotedir;

import org.apache.hadoop.fs.FileStatus;
import org.apache.hadoop.fs.FileSystem;

import java.io.IOException;
import java.io.InputStream;

public class HadoopRemoteFile extends AbstractRemoteFile {

    public final FileSystem fileSystem;
    public final FileStatus fileStatus;

    public HadoopRemoteFile(FileSystem fileSystem, FileStatus fileStatus) {
        super(fileStatus.getPath().getName());
        this.fileSystem = fileSystem;
        this.fileStatus = fileStatus;
    }

    @Override
    public InputStream openInputStream() throws IOException {
        return fileSystem.open(fileStatus.getPath());
    }

    @Override
    public long length() {
        return fileStatus.getLen();
    }
}
