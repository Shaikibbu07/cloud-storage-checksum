package com.biolab.storage;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobProperties;
import com.azure.storage.blob.options.BlobDownloadToFileOptions;
import com.azure.storage.common.ContentValidationAlgorithm;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AzureStorageServiceTest {

    private BlobServiceClient blobServiceClient;
    private BlobContainerClient containerClient;
    private AzureStorageService storageService;
    private BlobClient mockedBlobClient;

    @BeforeEach
    void setUp() {
        blobServiceClient = new BlobServiceClientBuilder()
                .connectionString("UseDevelopmentStorage=true")
                .buildClient();

        String containerName = "biolab-test-" + UUID.randomUUID().toString().replace("-", "");
        containerClient = blobServiceClient.getBlobContainerClient(containerName);
        containerClient.create();

        storageService = new AzureStorageService(
                containerClient,
                new ChecksumService()
        );
    }

    @Test
    void shouldUploadDownloadAndVerifyFile(@TempDir Path tempDir) throws Exception {
        Path originalFile = tempDir.resolve("original.txt");
        Files.writeString(originalFile, "Hello BioLab! Testing Azure checksum.");

        Path downloadedFile = tempDir.resolve("downloaded.txt");

        storageService.upload("test-file.txt", originalFile);

        Map<String, String> metadata = containerClient
                .getBlobClient("test-file.txt")
                .getProperties()
                .getMetadata();
        assertEquals(
                new ChecksumService().calculateSHA256(originalFile),
                metadata.get("sha256")
        );

        useMockedDownload(metadata, Files.readAllBytes(originalFile));
        storageService.downloadAndVerify("test-file.txt", downloadedFile);

        assertArrayEquals(
                Files.readAllBytes(originalFile),
                Files.readAllBytes(downloadedFile)
        );

        ArgumentCaptor<BlobDownloadToFileOptions> optionsCaptor =
                ArgumentCaptor.forClass(BlobDownloadToFileOptions.class);
        verify(mockedBlobClient).downloadToFileWithResponse(
                optionsCaptor.capture(),
                isNull(),
                isNull()
        );
        assertEquals(ContentValidationAlgorithm.CRC64, optionsCaptor.getValue().getContentValidationAlgorithm());
    }

    @Test
    void shouldRejectBlobWhenChecksumMetadataIsMissing(@TempDir Path tempDir) throws Exception {
        Path source = tempDir.resolve("source.txt");
        Path destination = tempDir.resolve("destination.txt");

        Files.writeString(source, "Original Azure file");
        Files.writeString(destination, "Keep this existing file");

        storageService.upload("missing-checksum.txt", source);
        BlobClient blobClient = containerClient.getBlobClient("missing-checksum.txt");
        blobClient.setMetadata(Map.of());
        useMockedDownload(blobClient.getProperties().getMetadata(), Files.readAllBytes(source));

        assertThrows(
                IOException.class,
                () -> storageService.downloadAndVerify("missing-checksum.txt", destination)
        );

        assertEquals("Keep this existing file", Files.readString(destination));
    }

    @Test
    void shouldRejectBlobWhenChecksumDoesNotMatch(@TempDir Path tempDir) throws Exception {
        Path source = tempDir.resolve("source.txt");
        Path destination = tempDir.resolve("destination.txt");

        Files.writeString(source, "Original Azure file");
        Files.writeString(destination, "Keep this existing file");

        storageService.upload("wrong-checksum.txt", source);
        BlobClient blobClient = containerClient.getBlobClient("wrong-checksum.txt");
        blobClient.setMetadata(Map.of("sha256", "incorrect-checksum"));
        useMockedDownload(blobClient.getProperties().getMetadata(), Files.readAllBytes(source));

        assertThrows(
                IOException.class,
                () -> storageService.downloadAndVerify("wrong-checksum.txt", destination)
        );

        assertEquals("Keep this existing file", Files.readString(destination));
    }

    private void useMockedDownload(Map<String, String> metadata, byte[] contents) throws Exception {
        BlobContainerClient mockedContainerClient = mock(BlobContainerClient.class);
        mockedBlobClient = mock(BlobClient.class);
        BlobProperties blobProperties = mock(BlobProperties.class);

        when(mockedContainerClient.getBlobClient(anyString())).thenReturn(mockedBlobClient);
        when(mockedBlobClient.getProperties()).thenReturn(blobProperties);
        when(blobProperties.getMetadata()).thenReturn(metadata);
        doAnswer(invocation -> {
            BlobDownloadToFileOptions options = invocation.getArgument(0);
            Files.write(Path.of(options.getFilePath()), contents);
            return null;
        }).when(mockedBlobClient).downloadToFileWithResponse(
                any(BlobDownloadToFileOptions.class),
                isNull(),
                isNull()
        );

        storageService = new AzureStorageService(mockedContainerClient, new ChecksumService());
    }

    @AfterEach
    void tearDown() {
        if (containerClient != null) {
            containerClient.deleteIfExists();
        }
    }
}
