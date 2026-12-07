package com.petstore.orderservice.api.dto.response;

import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter 
@Builder 
@NoArgsConstructor
@AllArgsConstructor
public class StockReservationResponse {
    /**
     * Kept for backwards compatibility. pet-service currently returns
     * {@code status=RESERVED} instead of a boolean, so success is derived
     * from either field.
     */
    private Boolean success;
    private String status;
    private String message;
    private UUID productId;
    private Integer quantity;

    public boolean isSuccess() {
        return Boolean.TRUE.equals(success) || "RESERVED".equalsIgnoreCase(status);
    }
}
