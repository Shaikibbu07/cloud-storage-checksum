# Cloud Storage Checksum

A Java 17 example of application-level SHA-256 integrity checks for files stored through AWS S3 and Azure Blob Storage. Both cloud implementations follow the `StorageService` interface while using provider-specific native transfer validation.

## How checksum verification works

```text
Application
  Upload / download
       |
       v
StorageService
  Shared upload and download-verification contract
       |
       +---------------------------+
       |                           |
       v                           v
S3StorageService            AzureStorageService
AWS S3                      Azure Blob Storage
Native SHA-256 selected     Native CRC64 transfer validation
       |                           |
       +-------------+-------------+
                     |
                     v
       Application-level SHA-256
       Stored as object/blob metadata
```

The two native transfer checksums are provider-specific; they are additional to the application's common SHA-256 check. On download, each service downloads to a temporary file, calculates its SHA-256, and compares it with the SHA-256 recorded in metadata. A match means the verified file can replace the destination. Missing metadata, a mismatch, or a failed download rejects the operation, cleans up the temporary file, and preserves any existing destination.

This shared contract makes application-level verification consistent across both providers without claiming that their native checksum mechanisms are identical.

## Project structure

```text
src/
  main/java/com/biolab/
    Main.java
    storage/
      AzureStorageService.java
      ChecksumService.java
      S3StorageService.java
      StorageService.java
  test/java/com/biolab/storage/
    AzureStorageServiceTest.java
    ChecksumServiceTest.java
    S3StorageServiceTest.java
docs/
  cloud-differences.md
  decision-note.md
```

## Requirements

- Java 17
- Maven
- Python 3 and pip (for Moto)
- Node.js and npm (for Azurite)

## Start the local emulators

The integration tests use local emulators and do not require real AWS or Azure credentials. Run each emulator in a separate terminal and leave both running while tests execute.

### Moto (S3)

Install Moto:

```bash
python3 -m pip install 'moto[server]'
```

Start the S3-compatible server:

```bash
moto_server -H 127.0.0.1 -p 5000
```

The S3 tests connect to `http://127.0.0.1:5000` with dummy credentials.

### Azurite (Azure Blob)

Install Azurite:

```bash
npm install -g azurite
```

Create its local data directory and start Blob Storage on localhost:

```bash
mkdir -p ~/azurite-data
azurite --silent --location ~/azurite-data --blobHost 127.0.0.1
```

Azurite's Blob Storage endpoint is `http://127.0.0.1:10000`. The tests use its development storage account.

## Run tests

With both emulators running, execute the complete suite:

```bash
mvn clean test
```

Run a provider-specific suite with:

```bash
mvn -Dtest=S3StorageServiceTest test
mvn -Dtest=AzureStorageServiceTest test
```

The suite contains four local checksum unit tests, three S3 integration tests against Moto, and three Azure tests. The S3 failure tests reject missing or incorrect SHA-256 metadata and confirm that the existing destination is preserved. Azurite is used for Azure uploads and metadata operations. Its tested version does not acknowledge the structured CRC64 download response, so Azure download responses are mocked while verifying that CRC64 was requested and exercising application-level SHA-256 success and failure handling. No real AWS or Azure cloud operations are performed by this test suite.

## Calculate a local file checksum

This is a local checksum demonstration only; `Main` does not provide interactive S3 or Azure upload/download. After compiling, run `Main` with an optional file path. If omitted, it calculates the checksum of `pom.xml`:

```bash
mvn -q compile
java -cp target/classes com.biolab.Main /path/to/file
```

See [the cloud checksum comparison](docs/cloud-differences.md) and [the engineering decision note](docs/decision-note.md) for design details and limitations.
