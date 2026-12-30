# AWS S3 vs Azure Blob Storage: Checksum Comparison

## 1. Checksum behavior

| Feature | AWS S3 | Azure Blob Storage |
|---|---|---|
| Native upload validation selected by this implementation | SHA-256 | CRC64-NVME (`ContentValidationAlgorithm.CRC64`) |
| Native download validation | `ChecksumMode.ENABLED` | `ContentValidationAlgorithm.CRC64` |
| Application checksum | SHA-256 | SHA-256 |
| Checksum storage | S3 object metadata and native checksum fields | Blob metadata and native checksum handling |
| Missing application checksum | Application rejects download | Application rejects download |
| Incorrect application checksum | Application rejects download | Application rejects download |

AWS S3 supports multiple native checksum algorithms, including CRC64-NVME, CRC32, CRC32C, and SHA-256. This implementation explicitly selects SHA-256 for S3.

## 2. Important behavioral differences

### Difference 1: Native checksum configuration

S3 supports explicitly selecting SHA-256 through its Java SDK. The SDK can validate returned checksums when `ChecksumMode.ENABLED` is used. S3 also supports other native algorithms; SHA-256 is the algorithm selected by this implementation.

Azure's Java SDK supports CRC64-NVME transfer validation through `ContentValidationAlgorithm.CRC64`. These are different native checksum algorithms and are not interchangeable.

### Difference 2: Emulator compatibility

Moto supports the tested S3 upload and download workflow.

Azurite supports the Azure upload and metadata operations exercised by the tests, but does not acknowledge the structured CRC64 download response used by this implementation in our test environment. Azure's download operation is therefore mocked in the integration tests, which verify that CRC64 is requested and exercise the application-level SHA-256 comparison.

### Difference 3: Application metadata

Both implementations store a SHA-256 checksum in custom metadata. This provides a consistent application-level verification mechanism even when the providers use different native checksum algorithms.

## 3. Common interface contract

Our `StorageService` interface provides:

- `upload(objectKey, source)`: uploads a file and records its SHA-256 checksum.
- `downloadAndVerify(objectKey, destination)`: downloads a file, verifies its SHA-256 checksum, and publishes it only after successful verification.

The common contract guarantees application-level SHA-256 verification. Native checksum behavior remains provider-specific.

## BioLab bucket integration

| Bucket | Purpose | Who can write? |
|---|---|---|
| `raw` | Original sequencing data and uploaded inputs | BioLab.run only |
| `work` | Files passed between pipeline steps | BioLab.run only |
| `result` | Outputs delivered by a run | BioLab.run only |
| `drive` | Team-shared files | Writers and owners |

The storage abstraction operates on any configured bucket or container without hardcoding these roles. BioLab.run's authorization and service-account layer must continue to enforce the write restrictions: `raw`, `work`, and `result` are writable only by BioLab.run, while `drive` follows team-role permissions. This checksum implementation does not replace or implement access control; checksum verification is an additional integrity guarantee.

## 4. Limitations

- Emulator tests do not replace tests against real AWS and Azure services.
- Azure CRC64 download validation is requested by the production implementation, but its response validation is mocked because of the observed Azurite limitation.
- Metadata-based SHA-256 verification protects against accidental corruption and inconsistency, but does not provide protection against an attacker who can modify both the file and its metadata.
- Large-file multipart and block-transfer behavior needs additional testing.

## 5. Official documentation

- AWS: <https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/s3-checksums.html>
- Azure: <https://learn.microsoft.com/azure/storage/blobs/storage-blob-download-java>
- Azure SDK API: <https://learn.microsoft.com/en-us/java/api/com.azure.storage.blob.options.blobdownloadtofileoptions?view=azure-java-stable>
- Moto: <https://docs.getmoto.org/>
- Azurite: <https://github.com/Azure/Azurite>

The comparison is based on the official AWS Java SDK checksum guide, Azure Java download validation guide, and Azure SDK 12.37.2 API reference.
