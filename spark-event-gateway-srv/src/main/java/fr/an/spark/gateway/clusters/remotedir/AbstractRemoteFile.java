package fr.an.spark.gateway.clusters.remotedir;

import java.io.IOException;
import java.io.InputStream;

/**
 * Abstraction for one file inside an {@link AbstractRemoteDir}, so callers do not depend
 * directly on java.io.File / Hadoop Path / etc.
 */
public abstract class AbstractRemoteFile {

    public final String fileName;

    protected AbstractRemoteFile(String fileName) {
        this.fileName = fileName;
    }

    public abstract InputStream openInputStream() throws IOException;

    public abstract long length();

    @Override
    public String toString() {
        return fileName;
    }
}
