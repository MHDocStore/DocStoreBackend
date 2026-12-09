// Service/UserService.java
package com.qicard.docstore.modules.users.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.common.utils.TranslationCacheManager;
import com.qicard.docstore.modules.auth.repository.SessionRepository;
import com.qicard.docstore.modules.users.dto.request.UserRequestDTO;
import com.qicard.docstore.modules.users.dto.request.UserUpdateDTO;
import com.qicard.docstore.modules.users.dto.response.SpecialityResponseDTO;
import com.qicard.docstore.modules.users.dto.response.UserResponse;
import com.qicard.docstore.modules.users.entity.Speciality;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.entity.UserProfile;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import com.qicard.docstore.modules.users.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final MerchantRepository merchantRepository;
    private final MerchantContactRepository merchantContactRepository;
    private final SessionRepository sessionRepository;
    private final UserPermissionRepository userPermissionRepository;
    private final AddressRepository addressRepository;
    private final UserProfileRepository userProfileRepository;
    private final SpecialityRepository specialityRepository;
    private final PasswordEncoder passwordEncoder;
    private final TranslationCacheManager translationCacheManager;

    // Create user with profile
    public UserResponse createUser(UserRequestDTO request, String lang) {
        log.info("Creating new user with role: {}", request.getRole());

        // Check if phone or email already exists
        if (userRepository.existsByPhone(request.getPhone())) {
            log.warn("User create rejected: phone already registered ({})", request.getPhone());
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.PHONE_ALREADY_REGISTERED,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.PHONE_ALREADY_REGISTERED, lang)
            );
        }

        if (request.getEmail() != null && userRepository.existsByEmail(request.getEmail())) {
            log.warn("User create rejected: email already registered ({})", request.getEmail());
            throw new DocStoreException(HttpStatus.CONFLICT,
                    ApiErrorCodes.EMAIL_ALREADY_REGISTERED,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.EMAIL_ALREADY_REGISTERED, lang));
        }

        // Create user
        User user = User.builder()
                .phone(request.getPhone())
                .email(request.getEmail())
                .role(request.getRole())
                .status(UserStatus.PENDING)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .passwordChangeRequired(request.getRole() != UserRole.DOCTOR)
                .build();

        Speciality speciality = null;

        // Set password for staff roles
        if (user.isStaffRole() && request.getPassword() != null) {
            user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        }else{
            //getting speciality by code from DB if found
            speciality = specialityRepository.findByCode(request.getSpecialityCode())
                    .orElseThrow(() -> new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.NOT_FOUND,
                            translationCacheManager.getCommonTranslationValue(ApiErrorCodes.NOT_FOUND, lang)));

        }

        User savedUser = userRepository.save(user);

        // Create profile
        UserProfile profile = UserProfile.builder()
                .user(savedUser)
                .fullName(request.getFullName())
                .speciality(speciality)
                .clinicName(request.getClinicName())
                .governorate(request.getGovernorate())
                .licenseNumber(request.getLicenseNumber())
                .avatarUrl(request.getAvatarUrl())
                .build();

        userProfileRepository.save(profile);
        savedUser.setProfile(profile);

        log.info("User created: user={} role={} status={}", savedUser.getId(), savedUser.getRole(), savedUser.getStatus());
        UserResponse response = mapToResponseDTO(savedUser);
        response.setFirstTimePassword(savedUser.isPasswordChangeRequired() ? request.getPassword() : null);
        return response;
    }

    // Get user by ID
    @Transactional(readOnly = true)
    public UserResponse getUserById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));
        return mapToResponseDTO(user);
    }

    // Get user by phone
    @Transactional(readOnly = true)
    public UserResponse getUserByPhone(String phone) {
        User user = userRepository.findByPhone(phone)
                .orElseThrow(() -> new RuntimeException("User not found with phone: " + phone));
        return mapToResponseDTO(user);
    }

    // Get user by email
    @Transactional(readOnly = true)
    public UserResponse getUserByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found with email: " + email));
        return mapToResponseDTO(user);
    }

    // Get all users
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAllActiveOrderByCreatedAtDesc().stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    // Get users by role
    @Transactional(readOnly = true)
    public List<UserResponse> getUsersByRole(UserRole role) {
        return userRepository.findByRoleOrderByCreatedAtDesc(role).stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    // Get users by status
    @Transactional(readOnly = true)
    public List<UserResponse> getUsersByStatus(UserStatus status) {
        // DELETED accounts always have deletedAt set, so they must be looked up
        // via the dedicated deleted-only query — findByStatusOrderByCreatedAtDesc
        // filters on deletedAt IS NULL and would never match them.
        List<User> users = status == UserStatus.DELETED
                ? userRepository.findAllDeletedOrderByDeletedAtDesc()
                : userRepository.findByStatusOrderByCreatedAtDesc(status);
        return users.stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    // Update user
    public UserResponse updateUser(UUID id, UserUpdateDTO updateDTO, String lang) {
        log.info("Updating user with id: {}", id);

        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.PHONE_ALREADY_REGISTERED, lang)
                ));

        // Update user fields
        if (updateDTO.getPhone() != null) {
            if (!updateDTO.getPhone().equals(user.getPhone()) &&
                    userRepository.existsByPhone(updateDTO.getPhone())) {
                throw new DocStoreException(
                        HttpStatus.CONFLICT,
                        ApiErrorCodes.PHONE_ALREADY_REGISTERED,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.PHONE_ALREADY_REGISTERED, lang)
                );
            }
            user.setPhone(updateDTO.getPhone());
        }

        if (updateDTO.getEmail() != null) {
            if (!updateDTO.getEmail().equals(user.getEmail()) &&
                    userRepository.existsByEmail(updateDTO.getEmail())) {
                throw new DocStoreException(
                        HttpStatus.CONFLICT,
                        ApiErrorCodes.EMAIL_ALREADY_REGISTERED,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.EMAIL_ALREADY_REGISTERED, lang)
                );
            }
            user.setEmail(updateDTO.getEmail());
        }

        if (updateDTO.getRole() != null) {
            user.setRole(updateDTO.getRole());
        }

        if (updateDTO.getStatus() != null) {
            user.setStatus(updateDTO.getStatus());
        }

        if (updateDTO.getPasswordChangeRequired() != null) {
            user.setPasswordChangeRequired(updateDTO.getPasswordChangeRequired());
        }

        if (updateDTO.getPassword() != null && !updateDTO.getPassword().isEmpty()) {
            user.setPasswordHash(passwordEncoder.encode(updateDTO.getPassword()));
        }

        // Update profile
        UserProfile profile = user.getProfile();
        if (profile != null) {
            if (updateDTO.getFullName() != null) profile.setFullName(updateDTO.getFullName());
            if(updateDTO.getSpecialityCode() != null){
                Speciality speciality = specialityRepository.findByCode(updateDTO.getSpecialityCode())
                        .orElseThrow(() -> new DocStoreException(
                                HttpStatus.NOT_FOUND,
                                ApiErrorCodes.NOT_FOUND,
                                translationCacheManager.getCommonTranslationValue(ApiErrorCodes.NOT_FOUND, lang)));
                profile.setSpeciality(speciality);
            }
            if (updateDTO.getClinicName() != null) profile.setClinicName(updateDTO.getClinicName());
            if (updateDTO.getGovernorate() != null) profile.setGovernorate(updateDTO.getGovernorate());
            if (updateDTO.getLicenseNumber() != null) profile.setLicenseNumber(updateDTO.getLicenseNumber());
            if (updateDTO.getAvatarUrl() != null) profile.setAvatarUrl(updateDTO.getAvatarUrl());
            if (updateDTO.getQiCardId() != null) profile.setQiCardId(updateDTO.getQiCardId());
            userProfileRepository.save(profile);
        }

        User updatedUser = userRepository.save(user);
        return mapToResponseDTO(updatedUser);
    }

    // Delete user (soft delete)
    public void deleteUser(UUID id) {
        log.info("Soft deleting user with id: {}", id);
        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));
        user.softDelete();
        userRepository.save(user);
    }

    // Hard delete user (admin only)
    @Transactional
    public void hardDeleteUser(UUID id) {
        log.info("Hard deleting user with id: {}", id);

        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));

        // Delete related records in the correct order (child tables first)

        // 1. Delete merchant if user is a MERCHANT
        if (user.getRole() == UserRole.MERCHANT) {
            merchantRepository.findByUserId(id).ifPresent(merchant -> {
                // Delete merchant contact first (if exists)
                if (merchant.getContact() != null) {
                    merchantContactRepository.delete(merchant.getContact());
                }
                // Delete the merchant
                merchantRepository.delete(merchant);
            });
        }

        // 2. Delete user permissions
        userPermissionRepository.deleteAllByUserId(id);

        // 3. Delete user addresses
        addressRepository.deleteByUserId(id);

        // 4. Delete user profile
        if (user.getProfile() != null) {
            userProfileRepository.delete(user.getProfile());
        }

        // 5. Delete user sessions (if they exist)
        sessionRepository.deleteAllByUserId(id);

        // 6. Finally delete the user
        userRepository.delete(user);

        log.info("Successfully hard deleted user with id: {}", id);
    }

    // Activate user
    public UserResponse activateUser(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));
        user.activate();
        User updatedUser = userRepository.save(user);
        log.info("User activated: user={} role={}", id, updatedUser.getRole());
        return mapToResponseDTO(updatedUser);
    }

    // Deactivate user
    public UserResponse deactivateUser(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));
        user.deactivate();
        User updatedUser = userRepository.save(user);
        log.warn("User deactivated: user={} role={}", id, updatedUser.getRole());
        return mapToResponseDTO(updatedUser);
    }

    // Accept terms
    public UserResponse acceptTerms(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));
        user.acceptTerms();
        User updatedUser = userRepository.save(user);
        return mapToResponseDTO(updatedUser);
    }

    // Update FCM token
    public void updateFcmToken(UUID id, String fcmToken) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));
        user.updateFcmToken(fcmToken);
        userRepository.save(user);
    }

    // Update preferred language ("ar"/"en") — called the moment the app's language toggle
    // changes, so push notifications use it right away rather than waiting for next login.
    public void updatePreferredLanguage(UUID id, String language) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));
        user.updatePreferredLanguage(language);
        userRepository.save(user);
    }

    // Regenerate a temporary password for a user who hasn't completed first-time login
    public UserResponse regenerateTemporaryPassword(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND,
                        "User not found."));

        String rawPassword = generateTemporaryPassword();
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setPasswordChangeRequired(true);
        User savedUser = userRepository.save(user);
        log.info("Temporary password regenerated: user={}", id);

        UserResponse response = mapToResponseDTO(savedUser);
        response.setFirstTimePassword(rawPassword);
        return response;
    }

    // Generates a secure 12-character URL-safe random password
    private String generateTemporaryPassword() {
        byte[] bytes = new byte[9];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // Helper method to map entity to DTO
    private UserResponse mapToResponseDTO(User user) {
        UserResponse.UserResponseBuilder builder = UserResponse.builder()
                .id(user.getId())
                .phone(user.getPhone())
                .email(user.getEmail())
                .role(user.getRole())
                .status(user.getStatus())
                .passwordChangeRequired(user.isPasswordChangeRequired())
                .termsAcceptedAt(user.getTermsAcceptedAt())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt());

        if (user.getProfile() != null) {
            builder.fullName(user.getProfile().getFullName())
                    .specialityCode(user.getProfile().getSpeciality()==null?""
                            :user.getProfile().getSpeciality().getCode())
                    .clinicName(user.getProfile().getClinicName())
                    .governorate(user.getProfile().getGovernorate())
                    .licenseNumber(user.getProfile().getLicenseNumber())
                    .avatarUrl(user.getProfile().getAvatarUrl())
                    .qiCardId(user.getProfile().getQiCardId());
        }

        if (user.getRole() == UserRole.MERCHANT) {
            merchantRepository.findByUserId(user.getId())
                    .ifPresent(merchant -> builder.merchantId(merchant.getId()));
        }

        return builder.build();
    }
}