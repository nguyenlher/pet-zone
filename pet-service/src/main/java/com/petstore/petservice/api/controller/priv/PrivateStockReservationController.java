package com.petstore.petservice.api.controller.priv;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.petservice.domain.service.PetReservationService;
import com.petstore.petservice.domain.service.StockReservationService;
import com.petstore.petservice.exception.InsufficientStockException;
import com.petstore.petservice.exception.LockAcquisitionException;
import com.petstore.petservice.exception.PetNotAvailableException;
import com.petstore.petservice.exception.ResourceNotFoundException;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import com.petstore.petservice.domain.model.enums.ReservationStatus;
import com.petstore.petservice.infra.entity.ReservationEntity;
import com.petstore.petservice.infra.repository.jpa.JpaReservationRepository;

@RestController
@RequestMapping("/private/stock")
@RequiredArgsConstructor
@Slf4j
public class PrivateStockReservationController {
    
    private final StockReservationService stockReservationService;
    private final PetReservationService petReservationService;
    private final JpaReservationRepository reservationRepository;
    
    /**
     * Reserve stock for a product (Idempotent if orderId is provided)
     * Used internally by order-service
     */
    @PostMapping("/products/{productId}/reserve")
    public ResponseEntity<ReservationResponse> reserveStock(
            @PathVariable UUID productId,
            @RequestParam Integer quantity,
            @RequestParam(required = false) UUID orderId) {
        
        log.info("Received stock reservation request - productId: {}, quantity: {}, orderId: {}", 
                 productId, quantity, orderId);

        // Idempotency check: if orderId is provided, check existing reservation
        if (orderId != null) {
            Optional<ReservationEntity> existing = reservationRepository
                    .findByOrderIdAndItemTypeAndItemId(orderId, "PRODUCT", productId);
            if (existing.isPresent() && existing.get().getStatus() != ReservationStatus.RELEASED) {
                log.info("Stock already reserved for order: {} and product: {} (Idempotent response)", orderId, productId);
                return ResponseEntity.ok(
                    ReservationResponse.builder()
                        .success(true)
                        .message("Stock already reserved for order")
                        .productId(productId)
                        .quantity(quantity)
                        .build()
                );
            }
        }
        
        try {
            stockReservationService.reserveStock(productId, quantity);

            if (orderId != null) {
                reservationRepository.save(ReservationEntity.builder()
                        .id(UUID.randomUUID())
                        .orderId(orderId)
                        .itemType("PRODUCT")
                        .itemId(productId)
                        .quantity(quantity)
                        .status(ReservationStatus.RESERVED)
                        .createdAt(Instant.now())
                        .expiredAt(Instant.now().plus(20, ChronoUnit.MINUTES))
                        .build());
            }
            
            return ResponseEntity.ok(
                ReservationResponse.builder()
                    .success(true)
                    .message("Stock reserved successfully")
                    .productId(productId)
                    .quantity(quantity)
                    .build()
            );
            
        } catch (InsufficientStockException e) {
            log.warn("Insufficient stock: {}", e.getMessage());
            return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ReservationResponse.builder()
                    .success(false)
                    .message(e.getMessage())
                    .productId(productId)
                    .quantity(quantity)
                    .build());
                    
        } catch (LockAcquisitionException e) {
            log.error("Lock acquisition failed: {}", e.getMessage());
            return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ReservationResponse.builder()
                    .success(false)
                    .message(e.getMessage())
                    .productId(productId)
                    .quantity(quantity)
                    .build());
                    
        } catch (ResourceNotFoundException e) {
            log.error("Product not found: {}", e.getMessage());
            return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ReservationResponse.builder()
                    .success(false)
                    .message(e.getMessage())
                    .productId(productId)
                    .quantity(quantity)
                    .build());
        }
    }
    
    /**
     * Restore stock (compensating transaction)
     * Used when order is cancelled or payment fails
     */
    @PostMapping("/products/{productId}/restore")
    public ResponseEntity<ReservationResponse> restoreStock(
            @PathVariable UUID productId,
            @RequestParam Integer quantity,
            @RequestParam(required = false) UUID orderId) {
        
        log.info("Received stock restoration request - productId: {}, quantity: {}, orderId: {}", 
                 productId, quantity, orderId);
        
        try {
            stockReservationService.restoreStock(productId, quantity);

            if (orderId != null) {
                reservationRepository.findByOrderIdAndItemTypeAndItemId(orderId, "PRODUCT", productId)
                        .ifPresent(r -> {
                            r.setStatus(ReservationStatus.RELEASED);
                            reservationRepository.save(r);
                        });
            }
            
            return ResponseEntity.ok(
                ReservationResponse.builder()
                    .success(true)
                    .message("Stock restored successfully")
                    .productId(productId)
                    .quantity(quantity)
                    .build()
            );
            
        } catch (Exception e) {
            log.error("Failed to restore stock: {}", e.getMessage(), e);
            return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ReservationResponse.builder()
                    .success(false)
                    .message("Failed to restore stock: " + e.getMessage())
                    .productId(productId)
                    .quantity(quantity)
                    .build());
        }
    }

    /**
     * Reserve a pet for an order (Idempotent if orderId is provided).
     * Transitions status from AVAILABLE to RESERVED.
     */
    @PostMapping("/pets/{petId}/reserve")
    public ResponseEntity<PetReservationResponse> reservePet(
            @PathVariable UUID petId,
            @RequestParam(required = false) UUID orderId) {
        log.info("Received pet reservation request - petId: {}, orderId: {}", petId, orderId);

        // Idempotency check: if orderId is provided, check existing reservation
        if (orderId != null) {
            Optional<ReservationEntity> existing = reservationRepository
                    .findByOrderIdAndItemTypeAndItemId(orderId, "PET", petId);
            if (existing.isPresent() && existing.get().getStatus() != ReservationStatus.RELEASED) {
                log.info("Pet already reserved for order: {} and petId: {} (Idempotent response)", orderId, petId);
                return ResponseEntity.ok(
                    PetReservationResponse.builder()
                        .success(true)
                        .message("Pet already reserved for order")
                        .petId(petId)
                        .build()
                );
            }
        }

        try {
            petReservationService.reservePet(petId);

            if (orderId != null) {
                reservationRepository.save(ReservationEntity.builder()
                        .id(UUID.randomUUID())
                        .orderId(orderId)
                        .itemType("PET")
                        .itemId(petId)
                        .quantity(1)
                        .status(ReservationStatus.RESERVED)
                        .createdAt(Instant.now())
                        .expiredAt(Instant.now().plus(20, ChronoUnit.MINUTES))
                        .build());
            }

            return ResponseEntity.ok(
                PetReservationResponse.builder()
                    .success(true)
                    .message("Pet reserved successfully")
                    .petId(petId)
                    .build()
            );

        } catch (PetNotAvailableException e) {
            log.warn("Pet not available: {}", e.getMessage());
            return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(PetReservationResponse.builder()
                    .success(false)
                    .message(e.getMessage())
                    .petId(petId)
                    .build());

        } catch (LockAcquisitionException e) {
            log.error("Lock acquisition failed for pet: {}", e.getMessage());
            return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(PetReservationResponse.builder()
                    .success(false)
                    .message(e.getMessage())
                    .petId(petId)
                    .build());

        } catch (ResourceNotFoundException e) {
            log.error("Pet not found: {}", e.getMessage());
            return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(PetReservationResponse.builder()
                    .success(false)
                    .message(e.getMessage())
                    .petId(petId)
                    .build());
        }
    }

    /**
     * Restore a pet availability (compensating transaction).
     * Transitions status from RESERVED back to AVAILABLE.
     */
    @PostMapping("/pets/{petId}/restore")
    public ResponseEntity<PetReservationResponse> restorePet(
            @PathVariable UUID petId,
            @RequestParam(required = false) UUID orderId) {
        log.info("Received pet restoration request - petId: {}, orderId: {}", petId, orderId);

        try {
            petReservationService.restorePet(petId);

            if (orderId != null) {
                reservationRepository.findByOrderIdAndItemTypeAndItemId(orderId, "PET", petId)
                        .ifPresent(r -> {
                            r.setStatus(ReservationStatus.RELEASED);
                            reservationRepository.save(r);
                        });
            }

            return ResponseEntity.ok(
                PetReservationResponse.builder()
                    .success(true)
                    .message("Pet restored successfully")
                    .petId(petId)
                    .build()
            );

        } catch (Exception e) {
            log.error("Failed to restore pet: {}", e.getMessage(), e);
            return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(PetReservationResponse.builder()
                    .success(false)
                    .message("Failed to restore pet: " + e.getMessage())
                    .petId(petId)
                    .build());
        }
    }
    
    /**
     * Response DTO for stock reservation/restoration operations
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReservationResponse {
        private boolean success;
        private String message;
        private UUID productId;
        private Integer quantity;
    }

    /**
     * Response DTO for pet reservation/restoration operations
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PetReservationResponse {
        private boolean success;
        private String message;
        private UUID petId;
    }
}
