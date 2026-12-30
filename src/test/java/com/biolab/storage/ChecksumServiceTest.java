package com.biolab.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ChecksumServiceTest {
    private final ChecksumService checksumService = new ChecksumService();

    @TempDir
    Path tempDir;

    @Test
    void sameFileContentProducesSameChecksum() throws IOException {
        Path firstFile = tempDir.resolve("first.txt");
        Path secondFile = tempDir.resolve("second.txt");
        Files.writeString(firstFile, "matching content");
        Files.writeString(secondFile, "matching content");

        assertEquals(
                checksumService.calculateSHA256(firstFile),
                checksumService.calculateSHA256(secondFile)
        );
    }

    @Test
    void differentFileContentProducesDifferentChecksums() throws IOException {
        Path firstFile = tempDir.resolve("first.txt");
        Path secondFile = tempDir.resolve("second.txt");
        Files.writeString(firstFile, "first content");
        Files.writeString(secondFile, "different content");

        assertNotEquals(
                checksumService.calculateSHA256(firstFile),
                checksumService.calculateSHA256(secondFile)
        );
    }

    @Test
    void emptyFileProducesExpectedChecksum() throws IOException {
        Path emptyFile = Files.createFile(tempDir.resolve("empty.txt"));

        assertEquals(
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                checksumService.calculateSHA256(emptyFile)
        );
    }

    @Test
    void inputStreamProducesSameChecksumAsFile() throws IOException {
        Path file = tempDir.resolve("stream-test.txt");
        Files.writeString(file, "BioLab checksum testing");

        String fileChecksum = checksumService.calculateSHA256(file);

        try (InputStream input = Files.newInputStream(file)) {
            String streamChecksum = checksumService.calculateSHA256(input);

            assertEquals(fileChecksum, streamChecksum);
        }
    }
}
