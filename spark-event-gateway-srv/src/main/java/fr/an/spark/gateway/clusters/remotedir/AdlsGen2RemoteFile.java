package fr.an.spark.gateway.clusters.remotedir;

import com.azure.storage.file.datalake.DataLakeFileClient;
import com.azure.storage.file.datalake.models.PathProperties;

import java.io.InputStream;

public class AdlsGen2RemoteFile extends AbstractRemoteFile {

    public final DataLakeFileClient fileClient;

    public AdlsGen2RemoteFile(DataLakeFileClient fileClient) {
        super(fileClient.getFileName());
        this.fileClient = fileClient;
    }

    @Override
    public InputStream openInputStream() {
        return fileClient.openInputStream().getInputStream();
    }

    @Override
    public long length() {
        PathProperties props = fileClient.getProperties();
        return props.getFileSize();
    }
}
