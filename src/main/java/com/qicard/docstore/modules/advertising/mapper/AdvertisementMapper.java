package com.qicard.docstore.modules.advertising.mapper;

import com.qicard.docstore.modules.advertising.dto.request.AdvertisementRequestDto;
import com.qicard.docstore.modules.advertising.dto.response.AdvertisementResponseDto;
import com.qicard.docstore.modules.advertising.entity.Advertisement;
import org.mapstruct.*;

/**
 * MapStruct mapper for {@link Advertisement}.
 *
 * <p>Uses {@code componentModel = "spring"} so Spring injects it as a bean.
 * {@code NullValuePropertyMappingStrategy.IGNORE} is applied on updates so
 * only non-null fields in the request DTO overwrite the existing entity values.
 */
@Mapper(
    componentModel = "spring",
    nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE
)
public interface AdvertisementMapper {

    /** Converts a request DTO into a new entity ready for persisting. */
    Advertisement toEntity(AdvertisementRequestDto dto);

    /** Converts a persisted entity into the full response DTO (used by Admin). */
    AdvertisementResponseDto toResponseDto(Advertisement entity);

    /**
     * Applies non-null fields from the request DTO onto an existing entity.
     * Called during update operations — the entity is passed as the merge target.
     */
    @Mapping(target = "id",        ignore = true)
    void updateEntityFromDto(AdvertisementRequestDto dto, @MappingTarget Advertisement entity);
}
