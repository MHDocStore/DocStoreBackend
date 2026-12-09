package com.qicard.docstore.modules.users.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.users.dto.request.SpecialityRequestDTO;
import com.qicard.docstore.modules.users.dto.response.SpecialityResponseDTO;
import com.qicard.docstore.modules.users.entity.Speciality;
import com.qicard.docstore.modules.users.repository.SpecialityRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class SpecialityService {

    private final SpecialityRepository specialityRepository;

    // Create Speciality
    public SpecialityResponseDTO createSpeciality(SpecialityRequestDTO request) {

        log.info("Creating Speciality: {}", request.getNameEn());

        // Check if code already exists
        if (specialityRepository.existsByCode(request.getCode())) {
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.SPECIALITY_ALREADY_EXIST,
                    "Speciality code already exists"
            );
        }

        // Check if nameEn already exists
        if (specialityRepository.existsByNameEnIgnoreCase(request.getNameEn())) {
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.SPECIALITY_ALREADY_EXIST,
                    "Speciality English nameEn already exists"
            );
        }

        // Check if nameAr already exists
        if (specialityRepository.existsByNameAr(request.getNameAr())) {
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.SPECIALITY_ALREADY_EXIST,
                    "Speciality Arabic nameEn already exists"
            );
        }

        Speciality speciality = Speciality.builder()
                .code(request.getCode())
                .nameEn(request.getNameEn())
                .nameAr(request.getNameAr())
                .imageUrl(request.getImageUrl())
                .isActive(true)
                .build();

        Speciality savedSpeciality = specialityRepository.save(speciality);

        return mapToResponse(savedSpeciality);
    }

    // Get Speciality by ID
    @Transactional(readOnly = true)
    public SpecialityResponseDTO getSpecialityById(UUID id) {

        Speciality speciality = specialityRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality not found"
                ));

        return mapToResponse(speciality);
    }

    // Get Speciality by Code
    @Transactional(readOnly = true)
    public SpecialityResponseDTO getSpecialityByCode(String code) {

        Speciality speciality = specialityRepository.findByCode(code.toUpperCase())
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality with code '" + code + "' was not found"
                ));

        return mapToResponse(speciality);
    }

    // Get all specialties
    @Transactional(readOnly = true)
    public List<SpecialityResponseDTO> getAllSpecialties() {

        return specialityRepository.findAllByOrderByCodeAsc()
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    // Get active specialties
    @Transactional(readOnly = true)
    public List<SpecialityResponseDTO> getActiveSpecialties() {

        return specialityRepository.findByIsActiveTrueOrderByCodeAsc()
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    // Get specialties by code search
    @Transactional(readOnly = true)
    public List<SpecialityResponseDTO> searchSpecialitiesByCode(String code) {

        return specialityRepository.findByCodeContainingIgnoreCase(code)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    // Update Speciality
    public SpecialityResponseDTO updateSpeciality(
            UUID id,
            SpecialityRequestDTO request
    ) {

        log.info("Updating Speciality with ID: {}", id);

        Speciality speciality = specialityRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality not found"
                ));

        // Update code if provided
        if (request.getCode() != null && !request.getCode().isEmpty()) {
            String newCode = request.getCode().toUpperCase();

            if (!speciality.getCode().equals(newCode)) {
                if (specialityRepository.existsByCodeAndIdNot(newCode, id)) {
                    throw new DocStoreException(
                            HttpStatus.CONFLICT,
                            ApiErrorCodes.SPECIALITY_ALREADY_EXIST,
                            "Speciality code '" + newCode + "' already exists"
                    );
                }
                speciality.setCode(newCode);
            }
        }

        // Update English nameEn if provided
        if (request.getNameEn() != null) {
            if (specialityRepository.existsByNameEnIgnoreCaseAndIdNot(
                    request.getNameEn(),
                    id
            )) {
                throw new DocStoreException(
                        HttpStatus.CONFLICT,
                        ApiErrorCodes.SPECIALITY_ALREADY_EXIST,
                        "Speciality English nameEn already exists"
                );
            }

            speciality.setNameEn(request.getNameEn());
        }

        // Update Arabic nameEn if provided
        if (request.getNameAr() != null) {

            if (specialityRepository.existsByNameArAndIdNot(
                    request.getNameAr(),
                    id
            )) {

                throw new DocStoreException(
                        HttpStatus.CONFLICT,
                        ApiErrorCodes.SPECIALITY_ALREADY_EXIST,
                        "Speciality Arabic nameEn already exists"
                );
            }

            speciality.setNameAr(request.getNameAr());
        }

        if(request.getImageUrl() != null){
            speciality.setImageUrl(request.getImageUrl());
        }

        // Update active status if provided
        speciality.setActive(request.isActive());

        Speciality updatedSpeciality = specialityRepository.save(speciality);

        return mapToResponse(updatedSpeciality);
    }

    // Soft delete Speciality
    public void deleteSpeciality(UUID id) {

        log.info("Deleting Speciality with ID: {}", id);

        Speciality speciality = specialityRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality not found"
                ));

        speciality.softDelete();

        specialityRepository.save(speciality);
    }

    // Activate Speciality
    public SpecialityResponseDTO activateSpeciality(UUID id) {

        Speciality speciality = specialityRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality not found"
                ));

        speciality.setActive(true);

        Speciality updatedSpeciality =
                specialityRepository.save(speciality);

        return mapToResponse(updatedSpeciality);
    }

    // Activate Speciality by Code
    public SpecialityResponseDTO activateSpecialityByCode(String code) {

        Speciality speciality = specialityRepository.findByCode(code.toUpperCase())
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality with code '" + code + "' was not found"
                ));

        speciality.setActive(true);

        Speciality updatedSpeciality = specialityRepository.save(speciality);

        return mapToResponse(updatedSpeciality);
    }

    // Deactivate Speciality
    public SpecialityResponseDTO deactivateSpeciality(UUID id) {

        Speciality speciality = specialityRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality not found"
                ));

        speciality.setActive(false);

        Speciality updatedSpeciality =
                specialityRepository.save(speciality);

        return mapToResponse(updatedSpeciality);
    }

    // Deactivate Speciality by Code (NEW)
    public SpecialityResponseDTO deactivateSpecialityByCode(String code) {

        Speciality speciality = specialityRepository.findByCode(code.toUpperCase())
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality with code '" + code + "' was not found"
                ));

        speciality.setActive(false);

        Speciality updatedSpeciality = specialityRepository.save(speciality);

        return mapToResponse(updatedSpeciality);
    }

    // Delete Speciality by Code (NEW - Soft delete)
    public void deleteSpecialityByCode(String code) {

        log.info("Deleting Speciality with code: {}", code);

        Speciality speciality = specialityRepository.findByCode(code.toUpperCase())
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.NOT_FOUND,
                        "Speciality with code '" + code + "' was not found"
                ));

        speciality.softDelete();

        specialityRepository.save(speciality);
    }

    // Mapper
    private SpecialityResponseDTO mapToResponse(Speciality speciality) {

        return SpecialityResponseDTO.builder()
                .id(speciality.getId())
                .code(speciality.getCode())
                .nameEn(speciality.getNameEn())
                .nameAr(speciality.getNameAr())
                .imageUrl(speciality.getImageUrl())
                .isActive(speciality.isActive())
                .createdAt(speciality.getCreatedAt())
                .updatedAt(speciality.getUpdatedAt())
                .build();
    }
}