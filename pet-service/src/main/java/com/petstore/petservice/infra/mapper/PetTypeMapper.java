package com.petstore.petservice.infra.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.petstore.petservice.api.dto.request.PetTypeCreateRequest;
import com.petstore.petservice.api.dto.request.PetTypeUpdateRequest;
import com.petstore.petservice.api.dto.response.PetTypeResponse;
import com.petstore.petservice.domain.model.PetType;
import com.petstore.petservice.infra.entity.PetTypeEntity;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING,
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface PetTypeMapper {
    PetTypeEntity toEntity(PetType petType);
    PetType toDomain(PetTypeEntity entity);
    List<PetTypeEntity> toEntityList(List<PetType> petTypes);
    List<PetType> toDomainList(List<PetTypeEntity> entities);
    PetTypeResponse toResponse(PetType petType);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "isActive", constant = "true")
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    PetType toDomain(PetTypeCreateRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateDomain(@MappingTarget PetType petType, PetTypeUpdateRequest request);
}
