package com.biolab;

import com.biolab.storage.ChecksumService;

import java.io.IOException;
import java.nio.file.Path;

public class Main {
    public static void main(String[] args) {
        if (args.length > 1) {
            System.err.println("Usage: java com.biolab.Main <file>");
            return;
        }

        try {
            Path file = args.length == 1 ? Path.of(args[0]) : Path.of("pom.xml");
            ChecksumService checksumService = new ChecksumService();
            System.out.println(checksumService.calculateSHA256(file));
        } catch (IOException | IllegalArgumentException exception) {
            System.err.println("Unable to calculate checksum: " + exception.getMessage());
        }
    }
}
