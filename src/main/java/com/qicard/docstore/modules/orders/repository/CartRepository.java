package com.qicard.docstore.modules.orders.repository;

import com.qicard.docstore.modules.orders.entity.Cart;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CartRepository extends JpaRepository<Cart, UUID> {

    /**
     * All active (non-expired, non-deleted) carts for a doctor, newest first.
     *
     * <p>A doctor should only ever have one, but nothing in the schema enforces it:
     * two concurrent checkout requests can both find none and both create one. Binding
     * this query to an {@code Optional} made that race poison every later cart call with
     * "query did not return a unique result" until the carts expired — so it returns a
     * list, and {@link #findActiveByUserId} picks the newest.
     */
    @Query("""
            SELECT c FROM Cart c
            WHERE c.user.id = :userId
              AND c.expiresAt > :now
              AND c.deletedAt IS NULL
            ORDER BY c.createdAt DESC
            """)
    List<Cart> findActiveCartsByUserId(@Param("userId") UUID userId,
                                       @Param("now") Instant now);

    /**
     * The doctor's current active cart — the most recently created one when duplicates
     * exist. Empty if the doctor has no active cart.
     *
     * @param userId    the doctor's user ID
     * @param now       current timestamp used to filter out expired carts
     */
    default Optional<Cart> findActiveByUserId(UUID userId, Instant now) {
        return findActiveCartsByUserId(userId, now).stream().findFirst();
    }
}
