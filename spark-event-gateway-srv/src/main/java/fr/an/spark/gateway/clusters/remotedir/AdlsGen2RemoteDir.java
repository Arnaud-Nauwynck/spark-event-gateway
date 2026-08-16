package fr.an.spark.gateway.clusters.remotedir;

import com.azure.core.credential.TokenCredential;
import com.azure.storage.file.datalake.DataLakeDirectoryClient;
import com.azure.storage.file.datalake.DataLakeFileSystemClient;
import com.azure.storage.file.datalake.DataLakeServiceClient;
import com.azure.storage.file.datalake.DataLakeServiceClientBuilder;
import com.azure.storage.file.datalake.models.ListPathsOptions;
import com.azure.storage.file.datalake.models.PathItem;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link AbstractRemoteDir} backed by Azure Data Lake Storage Gen2 (hierarchical namespace),
 * via the Azure SDK {@code azure-storage-file-datalake}. Lets the same event-log reading code
 * be pointed at abfs://, abfss:// paths (ex: for {@code K8sSparkCluster}).
 */
@Slf4j
public class AdlsGen2RemoteDir extends AbstractRemoteDir {

    public final DataLakeFileSystemClient fileSystemClient;
    public final String dirPath;

    public AdlsGen2RemoteDir(DataLakeFileSystemClient fileSystemClient, String dirPath) {
        super(fileSystemClient.getFileSystemUrl() + "/" + dirPath);
        this.fileSystemClient = fileSystemClient;
        this.dirPath = dirPath;
    }

    /**
     * @param accountUrl ex: https://{account}.dfs.core.windows.net
     * @param fileSystemName ADLS Gen2 container / file system name
     * @param dirPath path of the root dir inside the file system, "" for the file system root
     */
    public static AdlsGen2RemoteDir create(String accountUrl, String fileSystemName, String dirPath, TokenCredential credential) {
        DataLakeServiceClient serviceClient = new DataLakeServiceClientBuilder()
                .endpoint(accountUrl)
                .credential(credential)
                .buildClient();
        DataLakeFileSystemClient fileSystemClient = serviceClient.getFileSystemClient(fileSystemName);
        return new AdlsGen2RemoteDir(fileSystemClient, dirPath == null ? "" : dirPath);
    }

    private DataLakeDirectoryClient directoryClient() {
        return fileSystemClient.getDirectoryClient(dirPath);
    }

    @Override
    public boolean exists() {
        return directoryClient().exists();
    }

    @Override
    public void mkdirs() {
        DataLakeDirectoryClient dirClient = directoryClient();
        if (!dirClient.exists()) {
            dirClient.create();
        }
    }

    @Override
    public List<String> listChildDirNames() {
        List<String> res = new ArrayList<>();
        try {
            var options = new ListPathsOptions().setPath(dirPath).setRecursive(false);
            for (PathItem item : fileSystemClient.listPaths(options, null)) {
                if (Boolean.TRUE.equals(item.isDirectory())) {
                    res.add(childName(item.getName()));
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to list child dirs of " + dirPath + " .. return empty list, no rethrow " + ex.getMessage());
        }
        return res;
    }

    @Override
    public List<AbstractRemoteFile> listFiles() {
        List<AbstractRemoteFile> res = new ArrayList<>();
        try {
            var options = new ListPathsOptions().setPath(dirPath).setRecursive(false);
            for (PathItem item : fileSystemClient.listPaths(options, null)) {
                if (!Boolean.TRUE.equals(item.isDirectory())) {
                    var fileClient = fileSystemClient.getFileClient(item.getName());
                    res.add(new AdlsGen2RemoteFile(fileClient));
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to list files of " + dirPath + " .. return empty list, no rethrow " + ex.getMessage());
        }
        return res;
    }

    private String childName(String fullPath) {
        int idx = fullPath.lastIndexOf('/');
        return (idx >= 0) ? fullPath.substring(idx + 1) : fullPath;
    }

    @Override
    public AdlsGen2RemoteDir child(String childDirName) {
        String childPath = dirPath.isEmpty() ? childDirName : dirPath + "/" + childDirName;
        return new AdlsGen2RemoteDir(fileSystemClient, childPath);
    }

    @Override
    public OutputStream openOutputStream(String fileName) throws IOException {
        String filePath = dirPath.isEmpty() ? fileName : dirPath + "/" + fileName;
        var fileClient = fileSystemClient.createFile(filePath, true);
        return fileClient.getOutputStream();
    }

    @Override
    public OutputStream openOutputStreamAppend(String fileName) throws IOException {
        // ADLS Gen2 file append requires flush/offset bookkeeping not modeled by a plain OutputStream;
        // not needed for K8sSparkCluster's read-only usage of this backend. Not supported for now.
        throw new UnsupportedOperationException("Append is not supported for AdlsGen2RemoteDir: " + fileName);
    }
}
