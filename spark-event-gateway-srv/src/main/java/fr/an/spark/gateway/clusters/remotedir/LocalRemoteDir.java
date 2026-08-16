package fr.an.spark.gateway.clusters.remotedir;

import fr.an.spark.gateway.utils.LsUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class LocalRemoteDir extends AbstractRemoteDir {

    public final File dir;

    public LocalRemoteDir(File dir) {
        super(dir.getPath());
        this.dir = dir;
    }

    @Override
    public boolean exists() {
        return dir.exists();
    }

    @Override
    public void mkdirs() {
        dir.mkdirs();
    }

    @Override
    public List<String> listChildDirNames() {
        File[] children = dir.listFiles(File::isDirectory);
        if (children == null) {
            return List.of();
        }
        List<String> res = new ArrayList<>(children.length);
        for (File child : children) {
            res.add(child.getName());
        }
        return res;
    }

    @Override
    public List<AbstractRemoteFile> listFiles() {
        File[] files = dir.listFiles();
        if (files == null) {
            return List.of();
        }
        return LsUtils.map(List.of(files), LocalRemoteFile::new);
    }

    @Override
    public LocalRemoteDir child(String childDirName) {
        return new LocalRemoteDir(new File(dir, childDirName));
    }

    @Override
    public OutputStream openOutputStream(String fileName) throws IOException {
        return new FileOutputStream(new File(dir, fileName));
    }

    @Override
    public OutputStream openOutputStreamAppend(String fileName) throws IOException {
        return new FileOutputStream(new File(dir, fileName), true);
    }
}
