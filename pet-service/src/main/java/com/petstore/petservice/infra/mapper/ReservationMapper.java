package com.petstore.petservice.infra.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.petstore.petservice.domain.model.Reservation;
import com.petstore.petservice.infra.entity.ReservationEntity;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING,
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface ReservationMapper {
    ReservationEntity toEntity(Reservation reservation);
    Reservation toDomain(ReservationEntity entity);
    List<ReservationEntity> toEntityList(List<Reservation> reservations);
    List<Reservation> toDomainList(List<ReservationEntity> entities);
}
