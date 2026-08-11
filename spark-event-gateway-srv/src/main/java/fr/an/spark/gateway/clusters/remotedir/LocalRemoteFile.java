package fr.an.spark.gateway.clusters.remotedir;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

public class LocalRemoteFile extends AbstractRemoteFile {

    public final File file;

    public LocalRemoteFile(File file) {
        super(file.getName());
        this.file = file;
    }

    @Override
    public InputStream openInputStream() throws IOException {
        return new FileInputStream(file);
    }

    @Override
    public long length() {
        return file.length();
    }
}
