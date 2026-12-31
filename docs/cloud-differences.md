# AWS S3 vs Azure Blob Storage: Checksum Comparison

## BioLab.run Bucket Model

According to the official BioLab.run documentation, each project has four Cloud Storage buckets:

| Bucket | Purpose | Write access |
|---|---|---|
| `raw` | Original sequencer data or uploaded input files | BioLab.run accounts only |
| `work` | Intermediate files passed between pipeline steps | BioLab.run accounts only |
| `result` | Outputs delivered by pipeline runs | BioLab.run accounts only |
| `drive` | Team-owned files shared according to roles | Writers and owners |

BioLab.run writes `raw`, `work`, and `result` through its accounts; this ensures results represent outputs of recorded runs.

## Integration with the Common Storage Interface

The `StorageService` abstraction works with a configured bucket or container without hardcoding BioLab's bucket roles. The application can configure separate storage instances for `raw`, `work`, `result`, and `drive`, all using the same upload and download-verification contract.

Bucket-specific authorization and write restrictions remain the responsibility of BioLab.run's application and cloud IAM layers. Checksum verification provides data-integrity checking; it does not replace access control or prove that a file came from an authorized pipeline run. This sample implements S3 and Azure backends; it does not implement BioLab.run's authorization layer or Google Cloud Storage.

Official reference: <https://docs.biolab.run/workspaces/buckets/>

## Checksum behavior

| Feature | AWS S3 | Azure Blob Storage |
|---|---|---|
| Native upload validation selected by this implementation | SHA-256 | CRC64-NVME (`ContentValidationAlgorithm.CRC64`) |
| Native download validation | `ChecksumMode.ENABLED` | `ContentValidationAlgorithm.CRC64` |
| Application checksum | SHA-256 | SHA-256 |
| Checksum storage | S3 object metadata and native checksum fields | Blob metadata and native checksum handling |
| Missing application checksum | Application rejects download | Application rejects download |
| Incorrect application checksum | Application rejects download | Application rejects download |

AWS S3 supports multiple native checksum algorithms, including CRC64-NVME, CRC32, CRC32C, and SHA-256. This implementation explicitly selects SHA-256 for S3.

## Important behavioral differences

### Difference 1: Native checksum configuration

S3 supports explicitly selecting SHA-256 through its Java SDK. The SDK can validate returned checksums when `ChecksumMode.ENABLED` is used. S3 also supports other native algorithms; SHA-256 is the algorithm selected by this implementation.

Azure's Java SDK supports CRC64-NVME transfer validation through `ContentValidationAlgorithm.CRC64`. These are different native checksum algorithms and are not interchangeable.

### Difference 2: Emulator compatibility

Moto supports the tested S3 upload and download workflow.

Azurite supports the Azure upload and metadata operations exercised by the tests, but does not acknowledge the structured CRC64 download response used by this implementation in our test environment. Azure's download operation is therefore mocked in the integration tests, which verify that CRC64 is requested and exercise the application-level SHA-256 comparison.

### Difference 3: Application metadata

Both implementations store a SHA-256 checksum in custom metadata. This provides a consistent application-level verification mechanism even when the providers use different native checksum algorithms.

## Common interface contract

The `StorageService` interface provides a common application-level contract:

- `upload(objectKey, source)` calculates the source file's SHA-256 before upload and records it as application metadata with the stored object.
- `downloadAndVerify(objectKey, destination)` downloads to a temporary location, reads the recorded SHA-256 metadata, calculates SHA-256 for the downloaded content, and compares the values. Missing or mismatched metadata/checksums fail the operation.

Only a successfully verified temporary file is moved to the destination. A failed download or verification leaves any existing destination untouched, and temporary files are cleaned up. Provider-native validation is an additional integrity layer; its algorithms and behavior are provider-specific and are not identical.

| Scenario | Expected behavior |
|---|---|
| Correct checksum | Download succeeds; verified file replaces the destination. |
| Incorrect checksum | Download is rejected; temporary data is cleaned up and existing destination is preserved. |
| Missing checksum metadata | Download is rejected; temporary data is cleaned up and existing destination is preserved. |
| Download interrupted | Operation fails; temporary data is cleaned up and existing destination is preserved. |
| Existing destination | Replaced only after successful checksum verification. |

## Limitations

- Emulator tests do not replace tests against real AWS and Azure services.
- Azure CRC64 download validation is requested by the production implementation, but its response validation is mocked because of the observed Azurite limitation.
- The four checksum tests run locally; the three S3 integration tests run against Moto. The three Azure tests use Azurite for upload and metadata operations, while mocking the Azure download response and asserting the requested CRC64 option.
- No real AWS or Azure cloud operations were performed.
- Metadata-based SHA-256 verification protects against accidental corruption and inconsistency, but does not provide protection against an attacker who can modify both the file and its metadata.
- Large-file multipart and block-transfer behavior needs additional testing.

## Official documentation

- AWS: <https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/s3-checksums.html>
- Azure: <https://learn.microsoft.com/azure/storage/blobs/storage-blob-download-java>
- Azure SDK API: <https://learn.microsoft.com/en-us/java/api/com.azure.storage.blob.options.blobdownloadtofileoptions?view=azure-java-stable>
- Moto: <https://docs.getmoto.org/>
- Azurite: <https://github.com/Azure/Azurite>

The comparison is based on the official AWS Java SDK checksum guide, Azure Java download validation guide, and Azure SDK 12.37.2 API reference.
