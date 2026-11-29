package com.petstore.petservice.domain.model;

import java.time.Instant;
import java.util.UUID;

import com.petstore.petservice.domain.model.enums.ReservationStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = lombok.AccessLevel.PRIVATE)
public class Reservation {
    UUID id;
    UUID orderId;
    String itemType;
    UUID itemId;
    Integer quantity;
    ReservationStatus status;
    Instant createdAt;
    Instant expiredAt;
}
