// com/qicard/docstore/common/mapper/TranslationMapper.java
package com.qicard.docstore.common.mapper;

import com.qicard.docstore.common.entity.TranslationModel;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface TranslationMapper {

    TranslationModel toResponseDto(TranslationModel entity);

    TranslationModel toEntity(TranslationModel dto);

    void updateEntityFromDto(TranslationModel dto, @MappingTarget TranslationModel entity);
}