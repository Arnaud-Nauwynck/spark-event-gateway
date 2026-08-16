package fr.an.spark.gateway.clusters.remotedir;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/**
 * Abstraction for listing/reading files in a directory (Spark event-log history dir),
 * so callers do not depend directly on java.io.File. Typical implementations: local
 * java.io.File based ({@link LocalRemoteDir}), or delegating to Hadoop's FileSystem
 * (ex: for hdfs://, s3a://, ... paths used by k8s clusters).
 */
public abstract class AbstractRemoteDir {

    public final String path;

    protected AbstractRemoteDir(String path) {
        this.path = path;
    }

    public abstract boolean exists();

    public abstract void mkdirs();

    public abstract List<String> listChildDirNames();

    public abstract List<AbstractRemoteFile> listFiles();

    public abstract AbstractRemoteDir child(String childDirName);

    /**
     * Opens an OutputStream to (over)write a file named {@code fileName} directly under this dir.
     * Not all implementations support writing (ex: a read-only remote history dir) and may throw
     * {@link UnsupportedOperationException}.
     */
    public abstract OutputStream openOutputStream(String fileName) throws IOException;

    /**
     * Opens an OutputStream to append to a file named {@code fileName} directly under this dir,
     * creating it if it doesn't exist. Not all implementations support append (ex: a read-only
     * remote history dir) and may throw {@link UnsupportedOperationException}.
     */
    public abstract OutputStream openOutputStreamAppend(String fileName) throws IOException;

    @Override
    public String toString() {
        return path;
    }
}
