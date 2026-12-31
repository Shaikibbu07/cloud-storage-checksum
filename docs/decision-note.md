# Engineering Decision Note: Cross-Cloud Storage Checksums

## Decision

Implement a shared Java storage interface with provider-specific AWS S3 and Azure Blob Storage implementations. Use SHA-256 as the common application-level integrity contract, while enabling each provider's native transfer checksum validation separately.

## Why Java?

Java was selected because it provides mature official AWS SDK v2 and Azure Blob Storage SDK support. Its built-in `MessageDigest` API provides SHA-256 without an additional hashing dependency. This also allows checksum calculation and verification to be shared between both providers.

## Design

The `StorageService` interface exposes `upload()` and `downloadAndVerify()`. Both implementations calculate SHA-256 before upload and store the result in object/blob metadata. During download, they retrieve the recorded checksum, calculate SHA-256 again, and compare the values.

Downloads use temporary files. A destination is replaced only after successful verification, protecting existing files from failed or corrupted downloads.

S3 uses native SHA-256 checksum support with `ChecksumMode.ENABLED`. Azure uses its CRC64-NVME transfer-validation option. These native mechanisms are provider-specific; the common interface promises application-level SHA-256 verification rather than identical native behavior.

## Testing and limitations

Ten tests pass: four local checksum unit tests, three S3 integration tests against Moto, and three Azure tests. Azure tests use Azurite for upload and metadata operations; the Azure download response is mocked because Azurite does not acknowledge the structured CRC64 response used by this implementation. The mock verifies that the SDK is asked to use CRC64 and exercises application-level checksum verification.

No real AWS or Azure cloud operations were performed. Emulator tests do not replace service-side validation against AWS and Azure.

Metadata-based SHA-256 verification detects accidental corruption and inconsistency, but does not protect against an attacker able to modify both the stored content and its metadata.

## AI disclosure

AI assistance was used for technical explanations, implementation suggestions, debugging guidance, and documentation review. The implementation was developed and tested locally, and the developer reviewed and evaluated the resulting code and test behavior.
