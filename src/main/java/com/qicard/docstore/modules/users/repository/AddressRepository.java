package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.Address;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AddressRepository extends JpaRepository<Address, UUID> {

    /**
     * Find all addresses for a specific user
     */
    List<Address> findByUserId(UUID userId);
    
    /**
     * Find all addresses for a specific user, ordered by creation date (newest first)
     */
    List<Address> findByUserIdOrderByCreatedAtDesc(UUID userId);
    
    /**
     * Find default address for a user
     */
    Optional<Address> findByUserIdAndDefaultAddressTrue(UUID userId);
    
    /**
     * Find address by ID and verify it belongs to user (security check)
     */
    Optional<Address> findByIdAndUserId(UUID id, UUID userId);
    
    /**
     * Check if user has any addresses
     */
    boolean existsByUserId(UUID userId);
    
    /**
     * Check if user has a default address
     */
    boolean existsByUserIdAndDefaultAddressTrue(UUID userId);
    
    /**
     * Count addresses for a user
     */
    long countByUserId(UUID userId);
    
    /**
     * Delete all addresses for a user (use with caution)
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM Address a WHERE a.user.id = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
    
    /**
     * Remove default flag from all addresses of a user
     */
    @Modifying
    @Transactional
    @Query("UPDATE Address a SET a.defaultAddress = false WHERE a.user.id = :userId AND a.defaultAddress = true")
    void clearDefaultFlagForUser(@Param("userId") UUID userId);
    
    /**
     * Find addresses by governorate (for regional analytics)
     */
    List<Address> findByGovernorate(String governorate);
    
    /**
     * Find addresses with coordinates (have lat/lng set)
     */
    @Query("SELECT a FROM Address a WHERE a.user.id = :userId AND a.lat IS NOT NULL AND a.lng IS NOT NULL")
    List<Address> findGeocodedAddressesByUserId(@Param("userId") UUID userId);

    /**
     * Finds an existing (non-deleted) address for this user that matches the
     * given full address text (case/whitespace-insensitive) or the exact
     * same coordinates — used to avoid saving the same address twice.
     */
    @Query("SELECT a FROM Address a WHERE a.user.id = :userId AND (" +
            "LOWER(TRIM(a.fullAddress)) = LOWER(TRIM(:fullAddress)) " +
            "OR (:lat IS NOT NULL AND :lng IS NOT NULL AND a.lat = :lat AND a.lng = :lng))")
    Optional<Address> findDuplicate(
            @Param("userId") UUID userId,
            @Param("fullAddress") String fullAddress,
            @Param("lat") BigDecimal lat,
            @Param("lng") BigDecimal lng);
}