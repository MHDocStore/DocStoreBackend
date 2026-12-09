package com.qicard.docstore.security.rbac;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.catalog.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

// "productSecurity" is the bean nameEn referenced in @PreAuthorize
@Component("productSecurity")
@RequiredArgsConstructor
public class ProductSecurity {

    private final ProductRepository productRepository;

    /**
     * Returns true if the authenticated merchant owns the given product.
     * Prevents merchants from reading or mutating other merchants' products.
     */
    public boolean isOwner(Authentication authentication, UUID productId) {
        if (!(authentication.getPrincipal() instanceof DocStorePrincipal principal)) {
            return false;
        }
        if (principal.merchantId() == null) {
            return false;
        }
        return productRepository.existsByIdAndMerchantId(productId, principal.merchantId());
    }
}
