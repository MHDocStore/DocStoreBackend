package com.qicard.docstore.security.rbac;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

// "merchantSecurity" is the Spring bean nameEn — referenced in @PreAuthorize
@Component("merchantSecurity")
@RequiredArgsConstructor
public class MerchantSecurity {

    /**
     * Returns true if the authenticated user is the MERCHANT that owns merchantId.
     * merchantId is embedded directly in the JWT for MERCHANT-role tokens (see JwtService),
     * so no DB lookup is needed here.
     */
    public boolean isOwner(Authentication authentication, UUID merchantId) {
        if (!(authentication.getPrincipal() instanceof DocStorePrincipal principal)) {
            return false;
        }
        return principal.merchantId() != null && principal.merchantId().equals(merchantId);
    }
}
