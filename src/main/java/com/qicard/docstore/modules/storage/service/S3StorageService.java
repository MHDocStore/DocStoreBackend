package com.qicard.docstore.modules.storage.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Uploads / deletes images and documents in S3. Replaces the old flow where
 * the Flutter client uploaded directly to Cloudinary and only sent the
 * resulting URL to the backend — uploads now go through this service instead.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class S3StorageService {

    private static final Set<String> ALLOWED_IMAGE_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif"
    );
    private static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024 * 1024; // 5 MB

    private static final Set<String> ALLOWED_DOCUMENT_CONTENT_TYPES = Set.of(
            "application/pdf", "image/jpeg", "image/png", "image/webp"
    );
    private static final long MAX_DOCUMENT_SIZE_BYTES = 10L * 1024 * 1024; // 10 MB

    /** Matches the bucket's existing images/{folder}/ layout — reject anything else. */
    private static final Set<String> ALLOWED_IMAGE_FOLDERS = Set.of(
            "brands", "categories", "merchants", "products"
    );

    private final S3Client s3Client;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    @Value("${aws.region}")
    private String region;

    /**
     * Uploads a single image under {@code images/<folder>/<uuid>.<ext>} and
     * returns its public URL (path-style — see S3Config for why).
     *
     * @param folder one of {@link #ALLOWED_IMAGE_FOLDERS} — matches the
     *               bucket's existing images/brands, images/categories,
     *               images/merchants, images/products layout.
     */
    public String uploadImage(MultipartFile file, String folder) {
        validateFile(file, ALLOWED_IMAGE_CONTENT_TYPES, MAX_IMAGE_SIZE_BYTES,
                "Only JPEG, PNG, WEBP, and GIF images are allowed.");
        validateFolder(folder);

        String extension = extractExtension(file.getOriginalFilename());
        String key = "images/" + folder + "/" + UUID.randomUUID() + extension;
        return putAndBuildUrl(file, key, "image");
    }

    public List<String> uploadImages(List<MultipartFile> files, String folder) {
        return files.stream().map(f -> uploadImage(f, folder)).toList();
    }

    /**
     * Uploads a merchant document (KYC / business license / ID, PDF or image)
     * under the bucket's flat {@code documents/} folder.
     */
    public String uploadDocument(MultipartFile file) {
        validateFile(file, ALLOWED_DOCUMENT_CONTENT_TYPES, MAX_DOCUMENT_SIZE_BYTES,
                "Only PDF, JPEG, PNG, and WEBP documents are allowed.");

        String extension = extractExtension(file.getOriginalFilename());
        String key = "documents/" + UUID.randomUUID() + extension;
        return putAndBuildUrl(file, key, "document");
    }

    /** Deletes an object given its full public URL (as returned by uploadImage/uploadDocument). */
    public void deleteObject(String publicUrl) {
        String key = extractKeyFromUrl(publicUrl);
        if (key == null) return;

        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build());
            log.info("S3 object deleted: key={}", key);
        } catch (S3Exception e) {
            log.error("S3 delete failed: key={} error={}", key, e.getMessage());
            throw new DocStoreException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    ApiErrorCodes.FILE_UPLOAD_FAILED,
                    "Failed to delete object from S3: " + e.getMessage());
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private String putAndBuildUrl(MultipartFile file, String key, String kind) {
        try {
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucketName)
                            .key(key)
                            .contentType(file.getContentType())
                            .contentLength(file.getSize())
                            .build(),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize())
            );
        } catch (IOException | S3Exception e) {
            log.error("S3 upload failed: kind={} key={} size={}b error={}", kind, key, file.getSize(), e.getMessage());
            throw new DocStoreException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    ApiErrorCodes.FILE_UPLOAD_FAILED,
                    "Failed to upload " + kind + " to S3: " + e.getMessage());
        }
        log.info("S3 upload ok: kind={} key={} size={}b", kind, key, file.getSize());
        return buildPublicUrl(key);
    }

    private void validateFile(MultipartFile file, Set<String> allowedContentTypes, long maxSizeBytes, String typeErrorMessage) {
        if (file == null || file.isEmpty()) {
            throw DocStoreException.badRequest("File is empty.");
        }
        if (file.getSize() > maxSizeBytes) {
            log.warn("Upload rejected (too large): {}b > {}b", file.getSize(), maxSizeBytes);
            throw new DocStoreException(HttpStatus.PAYLOAD_TOO_LARGE, ApiErrorCodes.FILE_UPLOAD_FAILED,
                    "File exceeds the " + (maxSizeBytes / (1024 * 1024)) + "MB size limit.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !allowedContentTypes.contains(contentType.toLowerCase())) {
            log.warn("Upload rejected (content type not allowed): {}", contentType);
            throw new DocStoreException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ApiErrorCodes.FILE_TYPE_NOT_ALLOWED,
                    typeErrorMessage);
        }
    }

    private void validateFolder(String folder) {
        if (folder == null || !ALLOWED_IMAGE_FOLDERS.contains(folder.toLowerCase())) {
            throw DocStoreException.badRequest(
                    "Invalid folder '" + folder + "'. Must be one of " + ALLOWED_IMAGE_FOLDERS + ".");
        }
    }

    private String extractExtension(String originalFilename) {
        if (originalFilename == null || !originalFilename.contains(".")) return "";
        return originalFilename.substring(originalFilename.lastIndexOf('.')).toLowerCase();
    }

    private String buildPublicUrl(String key) {
        // Path-style: https://s3.<region>.amazonaws.com/<bucket>/<key>
        return "https://s3." + region + ".amazonaws.com/" + bucketName + "/" + key;
    }

    private String extractKeyFromUrl(String publicUrl) {
        try {
            URI uri = URI.create(publicUrl);
            String expectedHost = "s3." + region + ".amazonaws.com";
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || !expectedHost.equalsIgnoreCase(uri.getHost())) return null;
            String path = uri.getPath(); // /<bucket>/<key...>
            String prefix = "/" + bucketName + "/";
            if (path == null || !path.startsWith(prefix)) return null;
            String key = URLDecoder.decode(path.substring(prefix.length()), StandardCharsets.UTF_8);
            if (!(key.startsWith("images/") || key.startsWith("documents/"))) return null;
            return key;
        } catch (Exception e) {
            return null;
        }
    }
}
