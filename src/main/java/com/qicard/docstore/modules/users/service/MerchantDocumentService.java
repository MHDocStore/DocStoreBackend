package com.qicard.docstore.modules.users.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.users.dto.request.CreateMerchantDocumentRequest;
import com.qicard.docstore.modules.users.dto.request.ReviewMerchantDocumentRequest;
import com.qicard.docstore.modules.users.dto.response.MerchantDocumentResponse;
import com.qicard.docstore.modules.users.entity.MerchantDocument;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.enums.MerchantDocumentStatus;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.mapper.MerchantDocumentMapper;
import com.qicard.docstore.modules.users.repository.MerchantDocumentRepository;
import com.qicard.docstore.modules.users.repository.MerchantRepository;
import com.qicard.docstore.modules.users.repository.UserRepository;
import com.qicard.docstore.modules.streaming.service.DashboardEventBus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MerchantDocumentService {

    private final MerchantDocumentRepository merchantDocumentRepository;
    private final MerchantRepository         merchantRepository;
    private final UserRepository             userRepository;
    private final MerchantDocumentMapper     merchantDocumentMapper;
    private final DashboardEventBus          eventBus;

    /**
     * DOCTOR callers only ever see APPROVED documents — everyone else (admin
     * back office, or the owning merchant checking on their own submissions)
     * sees the full list regardless of review status.
     */
    @Transactional(readOnly = true)
    public List<MerchantDocumentResponse> getByMerchantId(UUID merchantId, UserRole callerRole) {
        assertMerchantExists(merchantId);

        List<MerchantDocument> documents = callerRole == UserRole.DOCTOR
                ? merchantDocumentRepository.findByMerchantIdAndStatusAndDeletedAtIsNull(merchantId, MerchantDocumentStatus.APPROVED)
                : merchantDocumentRepository.findByMerchantIdAndDeletedAtIsNull(merchantId);

        return documents.stream()
                .map(merchantDocumentMapper::toResponse)
                .toList();
    }

    @Transactional
    public MerchantDocumentResponse create(UUID merchantId, CreateMerchantDocumentRequest req) {
        assertMerchantExists(merchantId);

        MerchantDocument document = MerchantDocument.builder()
                .merchantId(merchantId)
                .docLink(req.getDocLink())
                .docName(req.getDocName())
                .status(MerchantDocumentStatus.PENDING)
                .build();
        document.createNow();
        document = merchantDocumentRepository.save(document);

        log.info("Merchant document submitted: merchant={} document={} name='{}'",
                merchantId, document.getId(), document.getDocName());
        MerchantDocumentResponse response = merchantDocumentMapper.toResponse(document);
        eventBus.publishDocumentSubmitted(merchantId, response);
        return response;
    }

    /**
     * Cross-merchant admin KYC review queue — mirrors ProductService#getAll.
     * PENDING documents bubble to the top via the repository's ORDER BY.
     */
    @Transactional(readOnly = true)
    public Page<MerchantDocumentResponse> getAll(UUID merchantId, MerchantDocumentStatus status, Pageable pageable) {
        return merchantDocumentRepository.findAllFiltered(merchantId, status, pageable)
                .map(merchantDocumentMapper::toResponse);
    }

    /** Admin approves or rejects a pending document. Re-reviewing an already-decided document is rejected. */
    @Transactional
    public MerchantDocumentResponse review(UUID merchantId, UUID documentId, ReviewMerchantDocumentRequest req, UUID reviewerId) {
        assertMerchantExists(merchantId);

        if (req.getStatus() == MerchantDocumentStatus.PENDING) {
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.BAD_REQUEST,
                    "status must be APPROVED or REJECTED.");
        }

        MerchantDocument document = merchantDocumentRepository
                .findByIdAndMerchantIdAndDeletedAtIsNull(documentId, merchantId)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.MERCHANT_DOCUMENT_NOT_FOUND,
                        "Document not found."));

        if (document.getStatus() != MerchantDocumentStatus.PENDING) {
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.MERCHANT_DOCUMENT_ALREADY_REVIEWED,
                    "This document has already been reviewed.");
        }

        User reviewer = userRepository.findById(reviewerId)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "Reviewer not found."));

        document.setStatus(req.getStatus());
        document.setReviewedBy(reviewer);
        document.setReviewNote(req.getReviewNote());
        document.setReviewedAt(OffsetDateTime.now());
        document = merchantDocumentRepository.save(document);

        log.info("Merchant document reviewed: merchant={} document={} decision={} reviewer={}",
                merchantId, documentId, req.getStatus(), reviewerId);
        MerchantDocumentResponse response = merchantDocumentMapper.toResponse(document);
        eventBus.publishDocumentReviewed(merchantId, response);
        return response;
    }

    @Transactional
    public void delete(UUID merchantId, UUID documentId) {
        assertMerchantExists(merchantId);

        MerchantDocument document = merchantDocumentRepository
                .findByIdAndMerchantIdAndDeletedAtIsNull(documentId, merchantId)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Document not found."));

        document.softDelete();
        merchantDocumentRepository.save(document);
        log.info("Merchant document deleted: merchant={} document={}", merchantId, documentId);
    }

    private void assertMerchantExists(UUID merchantId) {
        if (!merchantRepository.existsById(merchantId)) {
            throw new DocStoreException(
                    HttpStatus.NOT_FOUND,
                    ApiErrorCodes.MERCHANT_NOT_FOUND,
                    "Merchant not found.");
        }
    }
}
