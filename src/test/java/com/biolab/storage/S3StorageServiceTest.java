package com.biolab.storage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.core.sync.RequestBody;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class S3StorageServiceTest {

    private S3Client s3Client;
    private S3StorageService storageService;

    private final String bucketName = "biolab-test-bucket-" + UUID.randomUUID().toString().replace("-", "");

    @BeforeEach
    void setUp() {
        s3Client = S3Client.builder()
                .endpointOverride(URI.create("http://127.0.0.1:5000"))
                .region(Region.US_EAST_1)
                .credentialsProvider(
                        StaticCredentialsProvider.create(
                                AwsBasicCredentials.create("test", "test")
                        )
                )
                .serviceConfiguration(
                        S3Configuration.builder()
                                .pathStyleAccessEnabled(true)
                                .build()
                )
                .build();

        s3Client.createBucket(
                CreateBucketRequest.builder()
                        .bucket(bucketName)
                        .build()
        );

        storageService = new S3StorageService(
                s3Client,
                bucketName,
                new ChecksumService()
        );
    }

    @Test
    void shouldUploadDownloadAndVerifyFile(@TempDir Path tempDir) throws Exception {
        Path originalFile = tempDir.resolve("original.txt");
        Files.writeString(originalFile, "Hello BioLab! Testing S3 checksum.");

        Path downloadedFile = tempDir.resolve("downloaded.txt");

        storageService.upload("test-file.txt", originalFile);
        storageService.downloadAndVerify("test-file.txt", downloadedFile);

        assertArrayEquals(
                Files.readAllBytes(originalFile),
                Files.readAllBytes(downloadedFile)
        );
    }

    @Test
    void shouldRejectObjectWhenChecksumMetadataIsMissing(@TempDir Path tempDir) throws Exception {
        Path source = tempDir.resolve("source.txt");
        Path destination = tempDir.resolve("destination.txt");

        Files.writeString(source, "Original S3 file");
        Files.writeString(destination, "Keep this existing file");

        storageService.upload("missing-checksum.txt", source);

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key("missing-checksum.txt")
                .build();

        s3Client.putObject(request, RequestBody.fromString("Original S3 file"));

        assertThrows(
                IOException.class,
                () -> storageService.downloadAndVerify("missing-checksum.txt", destination)
        );

        assertEquals("Keep this existing file", Files.readString(destination));
    }

    @Test
    void shouldRejectObjectWhenChecksumDoesNotMatch(@TempDir Path tempDir) throws Exception {
        Path source = tempDir.resolve("source.txt");
        Path destination = tempDir.resolve("destination.txt");

        Files.writeString(source, "Original S3 file");
        Files.writeString(destination, "Keep this existing file");

        storageService.upload("wrong-checksum.txt", source);

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key("wrong-checksum.txt")
                .metadata(Map.of("sha256", "incorrect-checksum"))
                .build();

        s3Client.putObject(request, RequestBody.fromString("Original S3 file"));

        assertThrows(
                IOException.class,
                () -> storageService.downloadAndVerify("wrong-checksum.txt", destination)
        );

        assertEquals("Keep this existing file", Files.readString(destination));
    }

    @AfterEach
    void tearDown() {
        if (s3Client != null) {
            s3Client.close();
        }
    }
}
