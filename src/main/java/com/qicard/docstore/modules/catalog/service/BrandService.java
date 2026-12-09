package com.qicard.docstore.modules.catalog.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.catalog.dto.BrandDTO;
import com.qicard.docstore.modules.catalog.entity.Brand;
import com.qicard.docstore.modules.catalog.mapper.BrandMapper;
import com.qicard.docstore.modules.catalog.repository.BrandRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BrandService {

    private final BrandRepository brandRepository;
    private final BrandMapper brandMapper;

    
    @Transactional
    public BrandDTO create(BrandDTO request) {
        if (brandRepository.existsByNameIgnoreCase(request.getName())) {
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.BRAND_ALREADY_EXISTS,
                    "A brand with nameEn '" + request.getName() + "' already exists"
            );
        }

        Brand brand = new Brand();
        brand.setName(request.getName());
        brand.setLogoUrl(request.getLogoUrl());

        Brand saved = brandRepository.save(brand);
        log.info("Brand created: id={}, nameEn={}", saved.getId(), saved.getName());
        return brandMapper.toDto(saved);
    }

    
    @Transactional(readOnly = true)
    public BrandDTO getById(UUID id) {
        Brand brand = findActiveOrThrow(id);
        return brandMapper.toDto(brand);
    }

    
    @Transactional(readOnly = true)
    public Page<BrandDTO> getAll(String search, Pageable pageable) {
        Page<Brand> brands = StringUtils.hasText(search)
                ? brandRepository.findAllByNameContainingIgnoreCaseAndDeletedAtIsNull(search.trim(), pageable)
                : brandRepository.findAllByDeletedAtIsNull(pageable);

        return brands.map(brandMapper::toDto);
    }

    
    @Transactional
    public BrandDTO update(UUID id, BrandDTO request) {
        Brand brand = findActiveOrThrow(id);

        if (brandRepository.existsByNameIgnoreCaseAndIdNot(request.getName(), id)) {
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.BRAND_ALREADY_EXISTS,
                    "A brand with nameEn '" + request.getName() + "' already exists"
            );
        }

        brand.setName(request.getName());
        brand.setLogoUrl(request.getLogoUrl());

        Brand saved = brandRepository.save(brand);
        log.info("Brand updated: id={}, nameEn={}", saved.getId(), saved.getName());
        return brandMapper.toDto(saved);
    }

    
    @Transactional
    public void delete(UUID id) {
        Brand brand = findActiveOrThrow(id);
        brand.setDeletedAt(OffsetDateTime.now());
        brandRepository.save(brand);
        log.info("Brand soft-deleted: id={}", id);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private Brand findActiveOrThrow(UUID id) {
        return brandRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Brand not found"
                ));
    }
}
