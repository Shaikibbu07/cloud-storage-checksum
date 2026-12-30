package com.biolab.storage;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ChecksumAlgorithm;
import software.amazon.awssdk.services.s3.model.ChecksumMode;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

public class S3StorageService implements StorageService {

    private final S3Client s3Client;
    private final String bucketName;
    private final ChecksumService checksumService;

    public S3StorageService(
            S3Client s3Client,
            String bucketName,
            ChecksumService checksumService) {

        this.s3Client = s3Client;
        this.bucketName = bucketName;
        this.checksumService = checksumService;
    }

    @Override
    public void upload(String objectKey, Path source) throws IOException {
        String checksum = checksumService.calculateSHA256(source);

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .checksumAlgorithm(ChecksumAlgorithm.SHA256)
                .metadata(Map.of("sha256", checksum))
                .build();

        s3Client.putObject(request, RequestBody.fromFile(source));

        System.out.println("File uploaded successfully!");
        System.out.println("SHA-256: " + checksum);
    }

    @Override
    public void downloadAndVerify(String objectKey, Path destination) throws IOException {
        Path absoluteDestination = destination.toAbsolutePath();
        Path parent = absoluteDestination.getParent();
        if (parent == null) {
            throw new IOException("Destination must have a parent directory: " + destination);
        }
        Files.createDirectories(parent);
        Path tempDirectory = Files.createTempDirectory(parent, "biolab-download-");
        Path tempFile = tempDirectory.resolve("download.part");

        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(objectKey)
                    .checksumMode(ChecksumMode.ENABLED)
                    .build();

            GetObjectResponse response = s3Client.getObject(request, tempFile);
            Map<String, String> metadata = response.metadata();
            String originalChecksum = metadata == null ? null : metadata.get("sha256");
            if (originalChecksum == null || originalChecksum.isBlank()) {
                throw new IOException("SHA-256 metadata not found: " + objectKey);
            }

            String downloadedChecksum = checksumService.calculateSHA256(tempFile);
            if (!originalChecksum.equalsIgnoreCase(downloadedChecksum)) {
                throw new IOException("Checksum mismatch! S3 integrity verification failed.");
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

            System.out.println("S3 download successful!");
            System.out.println("Checksum verified!");
        } finally {
            Files.deleteIfExists(tempFile);
            Files.deleteIfExists(tempDirectory);
        }
    }
}
