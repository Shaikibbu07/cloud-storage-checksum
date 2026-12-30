package com.biolab.storage;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.options.BlobDownloadToFileOptions;
import com.azure.storage.blob.options.BlobUploadFromFileOptions;
import com.azure.storage.common.ContentValidationAlgorithm;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

public class AzureStorageService implements StorageService {

    private final BlobContainerClient containerClient;
    private final ChecksumService checksumService;

    public AzureStorageService(
            BlobContainerClient containerClient,
            ChecksumService checksumService) {

        this.containerClient = containerClient;
        this.checksumService = checksumService;
    }

    @Override
    public void upload(String objectKey, Path source) throws IOException {
        String checksum = checksumService.calculateSHA256(source);
        BlobClient blobClient = containerClient.getBlobClient(objectKey);
        Map<String, String> metadata = Map.of("sha256", checksum);

        BlobUploadFromFileOptions options = new BlobUploadFromFileOptions(source.toString())
                .setMetadata(metadata)
                .setContentValidationAlgorithm(ContentValidationAlgorithm.CRC64);
        blobClient.uploadFromFileWithResponse(options, null, null);

        System.out.println("Azure upload successful!");
        System.out.println("SHA-256: " + checksum);
    }

    @Override
    public void downloadAndVerify(String objectKey, Path destination) throws IOException {
        BlobClient blobClient = containerClient.getBlobClient(objectKey);

        Path absoluteDestination = destination.toAbsolutePath();
        Path parent = absoluteDestination.getParent();
        if (parent == null) {
            throw new IOException("Destination must have a parent directory: " + destination);
        }
        Files.createDirectories(parent);
        Path tempDirectory = Files.createTempDirectory(parent, "biolab-download-");
        Path tempFile = tempDirectory.resolve("download.part");

        try {
            BlobDownloadToFileOptions options = new BlobDownloadToFileOptions(tempFile.toString())
                    .setContentValidationAlgorithm(ContentValidationAlgorithm.CRC64);
            blobClient.downloadToFileWithResponse(options, null, null);

            Map<String, String> metadata = blobClient.getProperties().getMetadata();
            String originalChecksum = metadata == null ? null : metadata.get("sha256");
            if (originalChecksum == null) {
                throw new IOException("SHA-256 metadata not found: " + objectKey);
            }

            String downloadedChecksum = checksumService.calculateSHA256(tempFile);
            if (!originalChecksum.equalsIgnoreCase(downloadedChecksum)) {
                throw new IOException("Checksum mismatch! Azure integrity verification failed.");
            }

            try {
                Files.move(
                        tempFile,
                        absoluteDestination,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (java.nio.file.AtomicMoveNotSupportedException exception) {
                Files.move(tempFile, absoluteDestination, StandardCopyOption.REPLACE_EXISTING);
            }

            System.out.println("Azure download successful!");
            System.out.println("Checksum verified!");
        } finally {
            Files.deleteIfExists(tempFile);
            Files.deleteIfExists(tempDirectory);
        }
    }
}
