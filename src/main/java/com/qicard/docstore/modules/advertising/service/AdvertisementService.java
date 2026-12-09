package com.qicard.docstore.modules.advertising.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.advertising.dto.request.AdvertisementRequestDto;
import com.qicard.docstore.modules.advertising.dto.response.AdvertisementResponseDto;
import com.qicard.docstore.modules.advertising.entity.Advertisement;
import com.qicard.docstore.modules.advertising.enums.AdvertisementStatus;
import com.qicard.docstore.modules.advertising.mapper.AdvertisementMapper;
import com.qicard.docstore.modules.advertising.repository.AdvertisementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdvertisementService {

    private final AdvertisementRepository advertisementRepository;
    private final AdvertisementMapper advertisementMapper;

    // ──────────────────────────────────────────────────────────────────
    // Doctor-facing (public read)
    // ──────────────────────────────────────────────────────────────────

    /**
     * Returns all ACTIVE, non-deleted advertisements sorted by display order.
     * Called by the doctor's home feed.
     */
    @Transactional(readOnly = true)
    public List<AdvertisementResponseDto> getActiveAdvertisements() {
        return advertisementRepository
            .findByStatusAndDeletedAtIsNullOrderByDisplayOrderAsc(AdvertisementStatus.ACTIVE)
            .stream()
            .map(advertisementMapper::toResponseDto)
            .toList();
    }

    // ──────────────────────────────────────────────────────────────────
    // Admin management
    // ──────────────────────────────────────────────────────────────────

    /**
     * Returns ALL non-deleted advertisements (ACTIVE + INACTIVE) for Admin.
     */
    @Transactional(readOnly = true)
    public List<AdvertisementResponseDto> getAllAdvertisements() {
        return advertisementRepository
            .findByDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc()
            .stream()
            .map(advertisementMapper::toResponseDto)
            .toList();
    }

    /**
     * Returns a single advertisement by ID. Throws 404 if not found or soft-deleted.
     */
    @Transactional(readOnly = true)
    public AdvertisementResponseDto getAdvertisementById(UUID id) {
        Advertisement ad = findActiveOrThrow(id);
        return advertisementMapper.toResponseDto(ad);
    }

    /**
     * Creates a new advertisement.
     * If {@code status} is not provided in the request, it defaults to ACTIVE
     * (set in the entity's {@code @Builder.Default}).
     */
    @Transactional
    public AdvertisementResponseDto createAdvertisement(AdvertisementRequestDto requestDto) {
        Advertisement ad = advertisementMapper.toEntity(requestDto);

        // Apply explicit status from request (entity default is ACTIVE if null)
        if (requestDto.getStatus() != null) {
            ad.setStatus(requestDto.getStatus());
        }

        Advertisement saved = advertisementRepository.save(ad);
        log.info("Advertisement created: id={}, name={}", saved.getId(), saved.getTitleEn());
        return advertisementMapper.toResponseDto(saved);
    }

    /**
     * Updates an existing advertisement.
     * Only non-null fields in the request DTO are applied (see mapper strategy).
     */
    @Transactional
    public AdvertisementResponseDto updateAdvertisement(UUID id, AdvertisementRequestDto requestDto) {
        Advertisement ad = findActiveOrThrow(id);
        advertisementMapper.updateEntityFromDto(requestDto, ad);
        Advertisement saved = advertisementRepository.save(ad);
        log.info("Advertisement updated: id={}", saved.getId());
        return advertisementMapper.toResponseDto(saved);
    }

    /**
     * Soft-deletes an advertisement by setting {@code deletedAt}.
     * The record is retained in the database for audit purposes.
     */
    @Transactional
    public void deleteAdvertisement(UUID id) {
        Advertisement ad = findActiveOrThrow(id);
        ad.setDeletedAt(OffsetDateTime.now());
        advertisementRepository.save(ad);
        log.info("Advertisement soft-deleted: id={}", id);
    }

    // ──────────────────────────────────────────────────────────────────
    // Private helpers
    // ──────────────────────────────────────────────────────────────────

    private Advertisement findActiveOrThrow(UUID id) {
        return advertisementRepository.findByIdAndDeletedAtIsNull(id)
            .orElseThrow(() -> new DocStoreException(
                HttpStatus.NOT_FOUND,
                ApiErrorCodes.AD_NOT_FOUND,
                "Advertisement not found with id: " + id
            ));
    }
}
