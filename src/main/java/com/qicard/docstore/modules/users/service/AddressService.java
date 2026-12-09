package com.qicard.docstore.modules.users.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.users.dto.AddressDTO;
import com.qicard.docstore.modules.users.dto.request.CreateAddressRequest;
import com.qicard.docstore.modules.users.entity.Address;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.mapper.AddressMapper;
import com.qicard.docstore.modules.users.repository.AddressRepository;
import com.qicard.docstore.modules.users.repository.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final AddressMapper addressMapper;

    /**
     * Create a new address for a user
     */
    @Transactional
    public AddressDTO createAddress(UUID userId, @Valid CreateAddressRequest addressRequest) {
        log.info("Creating new address for user: {}", userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found with ID: " + userId));

        // Avoid saving the same address twice — reuse the existing one instead.
        Optional<Address> duplicate = addressRepository.findDuplicate(
                userId, addressRequest.getFullAddress(), addressRequest.getLat(), addressRequest.getLng());

        if (duplicate.isPresent()) {
            log.info("Address already exists for user {} — returning existing address {}",
                    userId, duplicate.get().getId());
            return addressMapper.toDto(duplicate.get());
        }

        Address address = addressMapper.toEntity(addressRequest);
        address.setUser(user);

        // If this is the first address or marked as default, handle default logic
        boolean hasExistingAddresses = addressRepository.existsByUserId(userId);

        if (!hasExistingAddresses) {
            // First address becomes default automatically
            address.setDefaultAddress(true);
            log.info("First address for user {} - setting as default", userId);
        } else if (addressRequest.isDefaultAddress()) {
            // If setting as default, clear other defaults
            addressRepository.clearDefaultFlagForUser(userId);
            log.info("Setting new default address for user {}, cleared previous defaults", userId);
        }

        Address savedAddress = addressRepository.save(address);
        log.info("Address created successfully with ID: {}", savedAddress.getId());

        return addressMapper.toDto(savedAddress);
    }

    /**
     * Update an existing address
     */
    @Transactional
    public AddressDTO updateAddress(UUID userId, UUID addressId, AddressDTO addressDTO) {
        log.info("Updating address: {} for user: {}", addressId, userId);

        Address existingAddress = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ADDRESS_NOT_FOUND,
                        String.format("Address not found with ID: %s for user: %s", addressId, userId))
                );

        // Update fields
        existingAddress.setLabel(addressDTO.getLabel());
        existingAddress.setFullAddress(addressDTO.getFullAddress());
        existingAddress.setGovernorate(addressDTO.getGovernorate());

        if (addressDTO.getLat() != null && addressDTO.getLng() != null) {
            existingAddress.setLat(addressDTO.getLat());
            existingAddress.setLng(addressDTO.getLng());
        }

        // Handle default flag change
        boolean wasDefault = existingAddress.isDefaultAddress();
        boolean willBeDefault = addressDTO.isDefaultAddress();

        if (!wasDefault && willBeDefault) {
            // Setting this address as default - clear other defaults
            addressRepository.clearDefaultFlagForUser(userId);
            existingAddress.setDefaultAddress(true);
            log.info("Address {} set as new default", addressId);
        } else if (wasDefault && !willBeDefault) {
            // Removing default flag - need to ensure at least one default exists
            long addressCount = addressRepository.countByUserId(userId);
            if (addressCount > 1) {
                existingAddress.setDefaultAddress(false);
                log.info("Default flag removed from address: {}", addressId);
            } else {
                throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.ADDRESS_ONLY_ONE_REMAINING,
                        "Cannot remove default flag from the only address. Add another address first."
                );
            }
        } else {
            existingAddress.setDefaultAddress(willBeDefault);
        }

        Address savedAddress = addressRepository.save(existingAddress);
        log.info("Address updated successfully: {}", savedAddress.getId());

        return addressMapper.toDto(savedAddress);
    }

    /**
     * Get address by ID (with ownership verification)
     */
    @Transactional(readOnly = true)
    public AddressDTO getAddress(UUID userId, UUID addressId) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ADDRESS_NOT_FOUND,
                        String.format("Address not found with ID: %s for user: %s", addressId, userId))
                );

        return addressMapper.toDto(address);
    }

    /**
     * Get all addresses for a user
     */
    @Transactional(readOnly = true)
    public List<AddressDTO> getUserAddresses(UUID userId) {
        // Verify user exists
        if (!userRepository.existsById(userId)) {
            throw new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND,
                    "User not found with ID: " + userId);
        }

        List<Address> addresses = addressRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return addresses.stream()
                .map(addressMapper::toDto)
                .collect(Collectors.toList());
    }

    /**
     * Get default address for a user
     */
    @Transactional(readOnly = true)
    public AddressDTO getDefaultAddress(UUID userId) {
        Address address = addressRepository.findByUserIdAndDefaultAddressTrue(userId)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ADDRESS_NOT_FOUND,
                        "No default address found for user: " + userId));

        return addressMapper.toDto(address);
    }

    /**
     * Set an address as default
     */
    @Transactional
    public AddressDTO setDefaultAddress(UUID userId, UUID addressId) {
        log.info("Setting address {} as default for user: {}", addressId, userId);

        // Verify address belongs to user
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ADDRESS_NOT_FOUND,
                        String.format("Address not found with ID: %s for user: %s", addressId, userId))
                );

        // Clear existing default
        addressRepository.clearDefaultFlagForUser(userId);

        // Set new default
        address.setDefaultAddress(true);
        Address savedAddress = addressRepository.save(address);

        log.info("Address {} set as default successfully", addressId);
        return addressMapper.toDto(savedAddress);
    }

    /**
     * Delete an address
     */
    @Transactional
    public void deleteAddress(UUID userId, UUID addressId) {
        log.info("Deleting address: {} for user: {}", addressId, userId);

        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ADDRESS_NOT_FOUND,
                        String.format("Address not found with ID: %s for user: %s", addressId, userId))
                );

        // Check if this is the only address
        long addressCount = addressRepository.countByUserId(userId);

        if (addressCount == 1) {
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.ADDRESS_ONLY_ONE_REMAINING,
                    "Cannot delete the only address. Add another address before deleting."
            );
        }

        // If deleting default address, set another address as default
        boolean wasDefault = address.isDefaultAddress();

        // Soft delete — orders already placed against this address keep a
        // valid FK reference; the address just stops showing up in listings.
        address.softDelete();
        addressRepository.save(address);
        log.info("Address soft-deleted successfully: {}", addressId);

        if (wasDefault) {
            // Find the most recent address and set as default
            List<Address> remainingAddresses = addressRepository.findByUserIdOrderByCreatedAtDesc(userId);
            if (!remainingAddresses.isEmpty()) {
                Address newDefault = remainingAddresses.get(0);
                newDefault.setDefaultAddress(true);
                addressRepository.save(newDefault);
                log.info("New default address set: {}", newDefault.getId());
            }
        }
    }

    /**
     * Validate if an address is complete and geocoded
     */
    @Transactional(readOnly = true)
    public boolean isAddressComplete(UUID userId, UUID addressId) {
        AddressDTO address = getAddress(userId, addressId);

        return address.getFullAddress() != null && !address.getFullAddress().isEmpty()
                && address.getLat() != null
                && address.getLng() != null
                && address.getGovernorate() != null;
    }

    /**
     * Update geocoding information for an address
     */
    @Transactional
    public AddressDTO updateGeocoding(UUID userId, UUID addressId, BigDecimal lat, BigDecimal lng) {
        log.info("Updating geocoding for address: {}", addressId);

        AddressDTO addressDTO = getAddress(userId, addressId);

        if (lat == null || lng == null) {
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_REQUEST,
                    "Latitude and longitude cannot be null");
        }

        addressDTO.setLat(lat);
        addressDTO.setLng(lng);

        return updateAddress(userId, addressId, addressDTO);
    }

    /**
     * Bulk delete addresses for a user (admin only)
     */
    @Transactional
    public void deleteAllUserAddresses(UUID userId) {
        log.warn("Deleting all addresses for user: {}", userId);

        if (!userRepository.existsById(userId)) {
            throw new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND,
                    "User not found with ID: " + userId);
        }

        long deletedCount = addressRepository.countByUserId(userId);
        addressRepository.deleteByUserId(userId);

        log.info("Deleted {} addresses for user: {}", deletedCount, userId);
    }

    /**
     * Get addresses by governorate (for shipping zones or analytics)
     */
    @Transactional(readOnly = true)
    public List<AddressDTO> getAddressesByGovernorate(String governorate) {
        List<Address> addresses = addressRepository.findByGovernorate(governorate);
        return addresses.stream()
                .map(addressMapper::toDto)
                .collect(Collectors.toList());
    }

    /**
     * Ensure user has at least one address
     */
    @Transactional(readOnly = true)
    public boolean hasAddresses(UUID userId) {
        return addressRepository.existsByUserId(userId);
    }

    /**
     * Get the number of addresses for a user
     */
    @Transactional(readOnly = true)
    public long getAddressCount(UUID userId) {
        return addressRepository.countByUserId(userId);
    }
}