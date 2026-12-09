package com.qicard.docstore.modules.users.mapper;

import com.qicard.docstore.modules.users.dto.AddressDTO;
import com.qicard.docstore.modules.users.dto.request.CreateAddressRequest;
import com.qicard.docstore.modules.users.entity.Address;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface AddressMapper {
    
    @Mapping(target = "user", ignore = true)
    @Mapping(source = "defaultAddress", target = "defaultAddress")
    Address toEntity(AddressDTO dto);
    
    @Mapping(source = "defaultAddress", target = "defaultAddress")
    AddressDTO toDto(Address entity);

    @Mapping(target = "user", ignore = true)
    @Mapping(source = "defaultAddress", target = "defaultAddress")
    Address toEntity(CreateAddressRequest dto);

    @Mapping(source = "defaultAddress", target = "defaultAddress")
    CreateAddressRequest toRequest(Address entity);


    @Mapping(target = "id", ignore = true)
    @Mapping(target = "user", ignore = true)
    void updateEntity(AddressDTO dto, @MappingTarget Address entity);
}