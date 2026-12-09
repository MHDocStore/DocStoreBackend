package com.qicard.docstore.modules.storage.controller;

import com.qicard.docstore.modules.storage.service.S3StorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * Image and document upload endpoints, backed by S3 (replaces the old
 * client-side Cloudinary upload). Callers upload the file here first, get
 * back a URL, then pass that URL into the existing product/brand/merchant
 * document/etc. create-or-update endpoints exactly as before.
 */
@RestController
@RequestMapping("/api/v1/uploads")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Uploads", description = "Image and document upload to S3 storage")
public class UploadController {

    private final S3StorageService s3StorageService;

    @PostMapping(value = "/images", consumes = "multipart/form-data")
    @PreAuthorize("hasAnyRole('MERCHANT', 'SALES_REP', 'ADMIN')")
    @Operation(
            summary = "Upload one or more images",
            description = "Uploads images to S3 under images/{folder}/ and returns their public URLs. " +
                    "folder must be one of: products, brands, categories, merchants. " +
                    "Pass the returned URL(s) into imagesUrls / logoUrl / etc. on the " +
                    "relevant create-or-update endpoint. Max 5MB per file, " +
                    "JPEG/PNG/WEBP/GIF only.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Images uploaded"),
                    @ApiResponse(responseCode = "413", description = "File exceeds 5MB"),
                    @ApiResponse(responseCode = "415", description = "Unsupported file type")
            }
    )
    public Map<String, List<String>> uploadImages(
            @RequestParam("files") List<MultipartFile> files,
            @Parameter(description = "Image folder: products, brands, categories, or merchants")
            @RequestParam(defaultValue = "products") String folder
    ) {
        return Map.of("urls", s3StorageService.uploadImages(files, folder));
    }

    @PostMapping(value = "/documents", consumes = "multipart/form-data")
    @PreAuthorize("hasAnyRole('MERCHANT', 'SALES_REP', 'ADMIN', 'SUPPORT')")
    @Operation(
            summary = "Upload a merchant document",
            description = "Uploads a KYC / business-license / ID document to S3 under documents/ " +
                    "and returns its public URL. Pass the returned URL as docLink into " +
                    "POST /api/v1/merchants/{merchantId}/documents. Max 10MB, PDF/JPEG/PNG/WEBP only.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Document uploaded"),
                    @ApiResponse(responseCode = "413", description = "File exceeds 10MB"),
                    @ApiResponse(responseCode = "415", description = "Unsupported file type")
            }
    )
    public Map<String, String> uploadDocument(@RequestParam("file") MultipartFile file) {
        return Map.of("url", s3StorageService.uploadDocument(file));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Delete an uploaded image or document",
            description = "Admin-only: deletes the S3 object for a URL previously returned by an upload endpoint. " +
                    "Caller is responsible for also removing the URL from the owning entity " +
                    "(e.g. Product.imagesUrls, MerchantDocument) via its own update/delete endpoint.",
            responses = @ApiResponse(responseCode = "204", description = "Object deleted")
    )
    public void deleteObject(@RequestParam String url) {
        s3StorageService.deleteObject(url);
    }
}
