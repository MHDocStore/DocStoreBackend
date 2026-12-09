package com.qicard.docstore.modules.orders.repository;

import com.qicard.docstore.modules.orders.entity.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CartItemRepository extends JpaRepository<CartItem, UUID> {

    /**
     * Finds a cart item by its own ID and its parent cart ID.
     * The cart ID check ensures a doctor cannot manipulate items
     * belonging to another doctor's cart.
     *
     * @param itemId    the cart item ID
     * @param cartId    the cart that must own this item
     * @return          the cart item, or empty if not found or ownership mismatch
     */
    @Query("""
            SELECT ci FROM CartItem ci
            WHERE ci.id = :itemId
              AND ci.cart.id = :cartId
            """)
    Optional<CartItem> findByIdAndCartId(@Param("itemId") UUID itemId,
                                         @Param("cartId") UUID cartId);

    /**
     * Checks whether a product unit already exists in a given cart.
     * Used to prevent duplicate line items — instead the existing item's qty is updated.
     *
     * @param cartId        the cart to check
     * @param productUnitId the product unit to look for
     * @return              the existing cart item, or empty
     */
    @Query("""
            SELECT ci FROM CartItem ci
            WHERE ci.cart.id = :cartId
              AND ci.productUnit.id = :productUnitId
            """)
    Optional<CartItem> findByCartIdAndProductUnitId(@Param("cartId") UUID cartId,
                                                    @Param("productUnitId") UUID productUnitId);
}
