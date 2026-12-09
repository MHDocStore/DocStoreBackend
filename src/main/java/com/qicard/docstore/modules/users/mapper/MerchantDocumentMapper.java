package com.qicard.docstore.modules.users.mapper;

import com.qicard.docstore.modules.users.dto.response.MerchantDocumentResponse;
import com.qicard.docstore.modules.users.entity.MerchantDocument;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = org.mapstruct.ReportingPolicy.IGNORE
)
public interface MerchantDocumentMapper {

    @Mapping(target = "reviewedById", source = "reviewedBy.id")
    MerchantDocumentResponse toResponse(MerchantDocument merchantDocument);
}
