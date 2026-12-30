package com.biolab.storage;

import java.io.IOException;
import java.nio.file.Path;

public interface StorageService {

    void upload(String objectKey, Path source) throws IOException;

    void downloadAndVerify(String objectKey, Path destination) throws IOException;
}
