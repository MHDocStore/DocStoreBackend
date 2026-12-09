package com.qicard.docstore.modules.users.mapper;

import com.qicard.docstore.modules.users.dto.response.MerchantResponse;
import com.qicard.docstore.modules.users.entity.Merchant;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

//@Mapper(componentModel = "spring")
@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = org.mapstruct.ReportingPolicy.IGNORE
)
public interface MerchantMapper {

    // ── Full response ─────────────────────────────────────────

    @Mapping(target = "merchantId",            source = "merchant.id")
    @Mapping(target = "userId",                source = "merchant.user.id")
    @Mapping(target = "ownerFullName",         source = "merchant.user.profile.fullName")
    @Mapping(target = "email",                 source = "merchant.user.email")
    @Mapping(target = "phone",                 source = "merchant.user.phone")
    @Mapping(target = "governorate",           source = "merchant.governorate")
    @Mapping(target = "userStatus",            source = "merchant.user.status")
    @Mapping(target = "passwordChangeRequired",source = "merchant.user.passwordChangeRequired")
    @Mapping(target = "customerServicePhone",  source = "merchant.contact.customerServicePhone")
    @Mapping(target = "salesEmail",            source = "merchant.contact.salesEmail")
    @Mapping(target = "createdAt",             source = "merchant.createdAt")
    @Mapping(target = "updatedAt",             source = "merchant.updatedAt")
    @Mapping(target = "temporaryPassword",     source = "temporaryPassword")
    @Mapping(target = "logoUrl",               source = "merchant.logoUrl")
    MerchantResponse toResponse(Merchant merchant, String temporaryPassword);

    // Convenience overload — no temporary password (for GET / UPDATE responses)
    default MerchantResponse toResponse(Merchant merchant) {
        return toResponse(merchant, null);
    }
}