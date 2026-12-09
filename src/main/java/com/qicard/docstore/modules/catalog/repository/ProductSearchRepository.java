package com.qicard.docstore.modules.catalog.repository;

import com.qicard.docstore.modules.catalog.entity.Product;
import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import com.qicard.docstore.modules.catalog.enums.UnitType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Catalog feed and search repository — JPQL only, no native queries.
 *
 * Reflects the current Product entity structure:
 *   - brand      : @ManyToOne Brand  (replaces the old companyName String field)
 *   - category   : String            (the single classification field — specialityCode removed)
 *   - no companyName, no specialityCode
 *
 * Field-nameEn reference (JPQL uses Java field names, not DB column names):
 *   Product                  : nameEn, description, category, status, brand, merchant
 *   Brand                    : nameEn, logoUrl, id
 *   ProductUnit              : unitType, price, discountPrice
 *   ProductInstallmentConfig : available, maxMonths
 */
@Repository
public interface ProductSearchRepository extends JpaRepository<Product, UUID> {

    // =========================================================================
    // FEED — BEST SELLERS
    // =========================================================================

    /**
     * ACTIVE products ranked by order count, filtered to a categoryId.
     * categoryId is null → no filter, all categories returned.
     */
    @Query("""
            SELECT p FROM Product p
            WHERE p.status = :status
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
            ORDER BY (
                SELECT COUNT(oi)
                FROM OrderItem oi
                WHERE oi.product = p
            ) DESC
            """)
    List<Product> findBestSellers(
            @Param("status")   ProductStatus status,
            @Param("categoryId") UUID        categoryId,
            Pageable           pageable
    );

    // =========================================================================
    // FEED — NEW ARRIVALS
    // =========================================================================

    /**
     * Most recently created ACTIVE products filtered by categoryId.
     * Pass Pageable with Sort.by("createdAt").descending() from the service.
     */
    @Query("""
            SELECT p FROM Product p
            WHERE p.status = :status
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
            """)
    List<Product> findNewArrivals(
            @Param("status")   ProductStatus status,
            @Param("categoryId") UUID        categoryId,
            Pageable           pageable
    );

    // =========================================================================
    // FEED — FLASH SALES
    // =========================================================================

    /**
     * ACTIVE products that have at least one unit with a non-null discountPrice,
     * filtered by categoryId.
     * EXISTS avoids duplicate rows when a product has multiple discounted units.
     */
    @Query("""
            SELECT p FROM Product p
            WHERE p.status = :status
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND EXISTS (
                  SELECT 1 FROM ProductUnit u
                  WHERE u.product = p
                    AND u.discountPrice IS NOT NULL
              )
            """)
    List<Product> findFlashSales(
            @Param("status")   ProductStatus status,
            @Param("categoryId") UUID        categoryId,
            Pageable           pageable
    );

    // =========================================================================
    // CATALOG SEARCH — standard sort (price_asc / price_desc / newest)
    // =========================================================================

    /**
     * Full search with all optional filters. Sorting is handled via the Pageable.
     *
     * Text search (:q):
     *   Matched against p.nameEn and p.brand.nameEn (case-insensitive LIKE).
     *
     * Brand filtering — two independent optional params:
     *   :brandId   → exact UUID match on p.brand.id   (used when doctor picks from a brand list)
     *   :brandName → partial case-insensitive match on p.brand.nameEn (used for free-text brand filter)
     *
     * All params are nullable — null means "skip this filter".
     *
     * @param status       always ProductStatus.ACTIVE from the service
     * @param q            free-text search (null = skip)
     * @param category     exact match on Product.category (null = skip)
     * @param brandName    partial case-insensitive match on Brand.nameEn (null = skip)
     * @param unitType     exact match on ProductUnit.unitType (null = skip)
     * @param minPrice     lower bound on ProductUnit.price inclusive (null = skip)
     * @param maxPrice     upper bound on ProductUnit.price inclusive (null = skip)
     * @param installment  true = only installment-eligible products (null/false = skip)
     * @param discountOnly true = only products with a discounted unit (null/false = skip)
     */
    @Query(value = """
    SELECT * FROM (
        SELECT DISTINCT p.*,
            (SELECT MIN(pu2.price) FROM public.product_units pu2 
             WHERE pu2.product_id = p.id AND pu2.deleted_at IS NULL) as min_price
        FROM public.products p
        JOIN public.brands b ON b.id = p.brand_id
        WHERE p.status = CAST(:status AS VARCHAR)
          AND (CAST(:q AS varchar) IS NULL OR
               p.name_en ILIKE '%' || CAST(:q AS varchar) || '%' OR
               p.name_ar ILIKE '%' || CAST(:q AS varchar) || '%' OR
               b.name ILIKE '%' || CAST(:q AS varchar) || '%')
          AND (CAST(:category AS varchar) IS NULL OR CAST(p.category_id AS varchar) = CAST(:category AS varchar))
          AND (CAST(:merchantId AS varchar) IS NULL OR CAST(p.merchant_id AS varchar) = CAST(:merchantId AS varchar))
          AND (CAST(:brandName AS varchar) IS NULL OR b.name ILIKE '%' || CAST(:brandName AS varchar) || '%')
          AND (CAST(:unitType AS varchar) IS NULL OR EXISTS (
              SELECT 1 FROM public.product_units u
              WHERE u.product_id = p.id AND u.deleted_at IS NULL
                AND CAST(u.unit_type AS varchar) = CAST(:unitType AS varchar)))
          AND (CAST(:minPrice AS decimal) IS NULL OR EXISTS (
              SELECT 1 FROM public.product_units u
              WHERE u.product_id = p.id AND u.deleted_at IS NULL
                AND u.price >= CAST(:minPrice AS decimal)))
          AND (CAST(:maxPrice AS decimal) IS NULL OR EXISTS (
              SELECT 1 FROM public.product_units u
              WHERE u.product_id = p.id AND u.deleted_at IS NULL
                AND u.price <= CAST(:maxPrice AS decimal)))
          AND (CAST(:installment AS boolean) IS NULL OR CAST(:installment AS boolean) = FALSE OR EXISTS (
              SELECT 1 FROM public.product_installment_config c
              WHERE c.product_id = p.id AND c.deleted_at IS NULL AND c.available = TRUE))
          AND (CAST(:discountOnly AS boolean) IS NULL OR CAST(:discountOnly AS boolean) = FALSE OR EXISTS (
              SELECT 1 FROM public.product_units u
              WHERE u.product_id = p.id AND u.deleted_at IS NULL AND u.discount_price IS NOT NULL))
    ) AS products_with_min_price
    ORDER BY
        CASE WHEN :sort = 'price_asc' THEN min_price END ASC,
        CASE WHEN :sort = 'price_desc' THEN min_price END DESC,
        CASE WHEN :sort = 'newest' THEN created_at END DESC,
        created_at DESC
    """,
            countQuery = """
    SELECT COUNT(DISTINCT p.id) FROM public.products p
    JOIN public.brands b ON b.id = p.brand_id
    WHERE p.status = CAST(:status AS VARCHAR)
      AND (CAST(:q AS varchar) IS NULL OR
           p.name_en ILIKE '%' || CAST(:q AS varchar) || '%' OR
           p.name_ar ILIKE '%' || CAST(:q AS varchar) || '%' OR
           b.name ILIKE '%' || CAST(:q AS varchar) || '%')
      AND (CAST(:category AS varchar) IS NULL OR CAST(p.category_id AS varchar) = CAST(:category AS varchar))
      AND (CAST(:merchantId AS varchar) IS NULL OR CAST(p.merchant_id AS varchar) = CAST(:merchantId AS varchar))
      AND (CAST(:brandName AS varchar) IS NULL OR b.name ILIKE '%' || CAST(:brandName AS varchar) || '%')
      AND (CAST(:unitType AS varchar) IS NULL OR EXISTS (
          SELECT 1 FROM public.product_units u
          WHERE u.product_id = p.id AND u.deleted_at IS NULL
            AND CAST(u.unit_type AS varchar) = CAST(:unitType AS varchar)))
      AND (CAST(:minPrice AS decimal) IS NULL OR EXISTS (
          SELECT 1 FROM public.product_units u
          WHERE u.product_id = p.id AND u.deleted_at IS NULL
            AND u.price >= CAST(:minPrice AS decimal)))
      AND (CAST(:maxPrice AS decimal) IS NULL OR EXISTS (
          SELECT 1 FROM public.product_units u
          WHERE u.product_id = p.id AND u.deleted_at IS NULL
            AND u.price <= CAST(:maxPrice AS decimal)))
      AND (CAST(:installment AS boolean) IS NULL OR CAST(:installment AS boolean) = FALSE OR EXISTS (
          SELECT 1 FROM public.product_installment_config c
          WHERE c.product_id = p.id AND c.deleted_at IS NULL AND c.available = TRUE))
      AND (CAST(:discountOnly AS boolean) IS NULL OR CAST(:discountOnly AS boolean) = FALSE OR EXISTS (
          SELECT 1 FROM public.product_units u
          WHERE u.product_id = p.id AND u.deleted_at IS NULL AND u.discount_price IS NOT NULL))
    """,
            nativeQuery = true)
    Page<Product> searchProducts(
            @Param("status") String status,
            @Param("q") String q,
            @Param("category") String category,
            @Param("merchantId") String merchantId,
            @Param("brandName") String brandName,
            @Param("unitType") String unitType,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("installment") Boolean installment,
            @Param("discountOnly") Boolean discountOnly,
            @Param("sort") String sort,
            Pageable pageable
    );

    // =========================================================================
    // CATALOG SEARCH — best-sellers sort
    // =========================================================================

    /**
     * Same filters as searchProducts but ORDER BY order count DESC.
     * Kept as a separate query because ORDER BY an aggregate subquery
     * cannot be expressed through Pageable Sort.
     * Pass an unsorted Pageable from the service (offset/limit only).
     */
    @Query(value = """
    SELECT * FROM (
        SELECT DISTINCT 
            p.*,
            (SELECT COUNT(oi.id) FROM order_items oi WHERE oi.product_id = p.id) as order_count
        FROM products p
        LEFT JOIN brands b ON b.id = p.brand_id
        WHERE CAST(p.status AS varchar) = CAST(:status AS varchar)
          AND (CAST(:q AS varchar) IS NULL OR
               p.name_en ILIKE '%' || CAST(:q AS varchar) || '%' OR
               p.name_ar ILIKE '%' || CAST(:q AS varchar) || '%' OR
               b.name ILIKE '%' || CAST(:q AS varchar) || '%')
          AND (CAST(:category AS varchar) IS NULL OR CAST(p.category_id AS varchar) = CAST(:category AS varchar))
          AND (CAST(:merchantId AS varchar) IS NULL OR CAST(p.merchant_id AS varchar) = CAST(:merchantId AS varchar))
          AND (CAST(:brandName AS varchar) IS NULL OR
               b.name ILIKE '%' || CAST(:brandName AS varchar) || '%')
          AND (CAST(:unitType AS varchar) IS NULL OR EXISTS (
               SELECT 1 FROM product_units u
               WHERE u.product_id = p.id
                 AND u.deleted_at IS NULL
                 AND CAST(u.unit_type AS varchar) = CAST(:unitType AS varchar)))
          AND (CAST(:minPrice AS decimal) IS NULL OR EXISTS (
               SELECT 1 FROM product_units u
               WHERE u.product_id = p.id
                 AND u.deleted_at IS NULL
                 AND u.price >= CAST(:minPrice AS decimal)))
          AND (CAST(:maxPrice AS decimal) IS NULL OR EXISTS (
               SELECT 1 FROM product_units u
               WHERE u.product_id = p.id
                 AND u.deleted_at IS NULL
                 AND u.price <= CAST(:maxPrice AS decimal)))
          AND (CAST(:installment AS boolean) IS NULL OR CAST(:installment AS boolean) = FALSE OR EXISTS (
               SELECT 1 FROM product_installment_config c
               WHERE c.product_id = p.id
                 AND c.deleted_at IS NULL
                 AND c.available = TRUE))
          AND (CAST(:discountOnly AS boolean) IS NULL OR CAST(:discountOnly AS boolean) = FALSE OR EXISTS (
               SELECT 1 FROM product_units u
               WHERE u.product_id = p.id
                 AND u.deleted_at IS NULL
                 AND u.discount_price IS NOT NULL))
    ) AS products_with_count
    ORDER BY order_count DESC
    """,
            countQuery = """
    SELECT COUNT(DISTINCT p.id) FROM products p
    LEFT JOIN brands b ON b.id = p.brand_id
    WHERE CAST(p.status AS varchar) = CAST(:status AS varchar)
      AND (CAST(:q AS varchar) IS NULL OR
           p.name_en ILIKE '%' || CAST(:q AS varchar) || '%' OR
           p.name_ar ILIKE '%' || CAST(:q AS varchar) || '%' OR
           b.name ILIKE '%' || CAST(:q AS varchar) || '%')
      AND (CAST(:category AS varchar) IS NULL OR CAST(p.category_id AS varchar) = CAST(:category AS varchar))
      AND (CAST(:merchantId AS varchar) IS NULL OR CAST(p.merchant_id AS varchar) = CAST(:merchantId AS varchar))
      AND (CAST(:brandName AS varchar) IS NULL OR
           b.name ILIKE '%' || CAST(:brandName AS varchar) || '%')
      AND (CAST(:unitType AS varchar) IS NULL OR EXISTS (
           SELECT 1 FROM product_units u
           WHERE u.product_id = p.id
             AND u.deleted_at IS NULL
             AND CAST(u.unit_type AS varchar) = CAST(:unitType AS varchar)))
      AND (CAST(:minPrice AS decimal) IS NULL OR EXISTS (
           SELECT 1 FROM product_units u
           WHERE u.product_id = p.id
             AND u.deleted_at IS NULL
             AND u.price >= CAST(:minPrice AS decimal)))
      AND (CAST(:maxPrice AS decimal) IS NULL OR EXISTS (
           SELECT 1 FROM product_units u
           WHERE u.product_id = p.id
             AND u.deleted_at IS NULL
             AND u.price <= CAST(:maxPrice AS decimal)))
      AND (CAST(:installment AS boolean) IS NULL OR CAST(:installment AS boolean) = FALSE OR EXISTS (
           SELECT 1 FROM product_installment_config c
           WHERE c.product_id = p.id
             AND c.deleted_at IS NULL
             AND c.available = TRUE))
      AND (CAST(:discountOnly AS boolean) IS NULL OR CAST(:discountOnly AS boolean) = FALSE OR EXISTS (
           SELECT 1 FROM product_units u
           WHERE u.product_id = p.id
             AND u.deleted_at IS NULL
             AND u.discount_price IS NOT NULL))
    """,
            nativeQuery = true)
    Page<Product> searchProductsByBestSellers(
            @Param("status")      ProductStatus status,
            @Param("q")           String        q,
            @Param("category")    String        category,
            @Param("merchantId")  String        merchantId,
            @Param("brandName")   String        brandName,
            @Param("unitType")    String        unitType,
            @Param("minPrice")    BigDecimal    minPrice,
            @Param("maxPrice")    BigDecimal    maxPrice,
            @Param("installment") Boolean       installment,
            @Param("discountOnly") Boolean       discountOnly,
            Pageable              pageable
    );
    // =========================================================================
    // HELPER
    // =========================================================================

    /** Total confirmed order count for a product — used for the feed card metadata. */
    @Query("""
            SELECT COUNT(oi) FROM OrderItem oi
            WHERE oi.product = :product
            """)
    Long countOrdersByProduct(@Param("product") Product product);
}