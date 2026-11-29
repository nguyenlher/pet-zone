package com.petstore.petservice.api.rest.priv;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.petservice.domain.model.Reservation;
import com.petstore.petservice.domain.model.enums.ReservationStatus;
import com.petstore.petservice.domain.repository.ReservationRepository;
import com.petstore.petservice.domain.service.PetReservationService;
import com.petstore.petservice.domain.service.StockReservationService;
import com.petstore.petservice.domain.exception.InsufficientStockException;
import com.petstore.petservice.domain.exception.LockAcquisitionException;
import com.petstore.petservice.domain.exception.PetNotAvailableException;
import com.petstore.petservice.domain.exception.ResourceNotFoundException;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/private/stock")
@RequiredArgsConstructor
@Slf4j
public class StockReservationPrivateApi {
    
    private final StockReservationService stockReservationService;
    private final PetReservationService petReservationService;
    private final ReservationRepository reservationRepository;
    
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
            Optional<Reservation> existing = reservationRepository
                    .findByOrderIdAndItemTypeAndItemId(orderId, "PRODUCT", productId);
            if (existing.isPresent() && existing.get().getStatus() != ReservationStatus.RELEASED) {
                log.info("Reservation already exists for order: {} and product: {}, returning existing success", 
                         orderId, productId);
                return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ReservationResponse.builder()
                        .reservationId(existing.get().getId().toString())
                        .productId(productId)
                        .quantity(quantity)
                        .status("RESERVED")
                        .message("Stock already reserved for this order (idempotent)")
                        .build());
            }
        }
        
        try {
            // Reserve stock (decrements stock quantity)
            stockReservationService.reserveStock(productId, quantity);
            
            // Record reservation for reconciliation if orderId is provided
            if (orderId != null) {
                Instant now = Instant.now();
                reservationRepository.save(Reservation.builder()
                        .id(UUID.randomUUID())
                        .orderId(orderId)
                        .itemType("PRODUCT")
                        .itemId(productId)
                        .quantity(quantity)
                        .status(ReservationStatus.RESERVED)
                        .createdAt(now)
                        .expiredAt(now.plus(15, ChronoUnit.MINUTES))
                        .build());
            }

            return ResponseEntity.status(HttpStatus.CREATED)
                .body(ReservationResponse.builder()
                    .productId(productId)
                    .quantity(quantity)
                    .status("RESERVED")
                    .message("Stock reserved successfully")
                    .build());
                    
        } catch (InsufficientStockException e) {
            log.warn("Insufficient stock for product: {}", productId);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ReservationResponse.builder()
                    .productId(productId)
                    .quantity(quantity)
                    .status("FAILED")
                    .message(e.getMessage())
                    .build());
                    
        } catch (ResourceNotFoundException e) {
            log.warn("Product not found: {}", productId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ReservationResponse.builder()
                    .productId(productId)
                    .quantity(quantity)
                    .status("FAILED")
                    .message(e.getMessage())
                    .build());
                    
        } catch (LockAcquisitionException e) {
            log.warn("Lock acquisition failed for product: {}", productId);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ReservationResponse.builder()
                    .productId(productId)
                    .quantity(quantity)
                    .status("FAILED")
                    .message("Service temporarily busy, please try again")
                    .build());
        }
    }
    
    /**
     * Restore stock for a product (compensation logic)
     * Used internally by order-service when order creation fails
     */
    @PostMapping("/products/{productId}/restore")
    public ResponseEntity<ReservationResponse> restoreStock(
            @PathVariable UUID productId,
            @RequestParam Integer quantity,
            @RequestParam(required = false) UUID orderId) {
        
        log.info("Received stock restore request - productId: {}, quantity: {}, orderId: {}", 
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
                    .productId(productId)
                    .quantity(quantity)
                    .status("RESTORED")
                    .message("Stock restored successfully")
                    .build()
            );
        } catch (ResourceNotFoundException e) {
            log.warn("Product not found for restore: {}", productId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ReservationResponse.builder()
                    .productId(productId)
                    .quantity(quantity)
                    .status("FAILED")
                    .message(e.getMessage())
                    .build());
        } catch (LockAcquisitionException e) {
            log.warn("Lock acquisition failed for product restore: {}", productId);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ReservationResponse.builder()
                    .productId(productId)
                    .quantity(quantity)
                    .status("FAILED")
                    .message("Service temporarily busy, please try again")
                    .build());
        }
    }

    /**
     * Reserve a pet (transition status from AVAILABLE to RESERVED)
     * Idempotent if orderId is provided
     */
    @PostMapping("/pets/{petId}/reserve")
    public ResponseEntity<PetReservationResponse> reservePet(
            @PathVariable UUID petId,
            @RequestParam(required = false) UUID orderId) {

        log.info("Received pet reservation request - petId: {}, orderId: {}", petId, orderId);

        // Idempotency check: if orderId is provided, check existing reservation
        if (orderId != null) {
            Optional<Reservation> existing = reservationRepository
                    .findByOrderIdAndItemTypeAndItemId(orderId, "PET", petId);
            if (existing.isPresent() && existing.get().getStatus() != ReservationStatus.RELEASED) {
                log.info("Pet reservation already exists for order: {} and pet: {}, returning existing success",
                        orderId, petId);
                return ResponseEntity.status(HttpStatus.CREATED)
                        .body(PetReservationResponse.builder()
                                .petId(petId)
                                .status("RESERVED")
                                .message("Pet already reserved for this order (idempotent)")
                                .build());
            }
        }

        try {
            petReservationService.reservePet(petId);

            // Record reservation for reconciliation if orderId is provided
            if (orderId != null) {
                Instant now = Instant.now();
                reservationRepository.save(Reservation.builder()
                        .id(UUID.randomUUID())
                        .orderId(orderId)
                        .itemType("PET")
                        .itemId(petId)
                        .quantity(1)
                        .status(ReservationStatus.RESERVED)
                        .createdAt(now)
                        .expiredAt(now.plus(15, ChronoUnit.MINUTES))
                        .build());
            }

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("RESERVED")
                            .message("Pet reserved successfully")
                            .build());

        } catch (PetNotAvailableException e) {
            log.warn("Pet not available for reservation: {}", petId);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("FAILED")
                            .message(e.getMessage())
                            .build());

        } catch (ResourceNotFoundException e) {
            log.warn("Pet not found: {}", petId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("FAILED")
                            .message(e.getMessage())
                            .build());

        } catch (LockAcquisitionException e) {
            log.warn("Lock acquisition failed for pet: {}", petId);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("FAILED")
                            .message("Service temporarily busy, please try again")
                            .build());
        }
    }

    /**
     * Restore a pet (transition status from RESERVED back to AVAILABLE)
     * Compensating action when order creation fails
     */
    @PostMapping("/pets/{petId}/restore")
    public ResponseEntity<PetReservationResponse> restorePet(
            @PathVariable UUID petId,
            @RequestParam(required = false) UUID orderId) {

        log.info("Received pet restore request - petId: {}, orderId: {}", petId, orderId);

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
                            .petId(petId)
                            .status("AVAILABLE")
                            .message("Pet restored to AVAILABLE successfully")
                            .build()
            );

        } catch (ResourceNotFoundException e) {
            log.warn("Pet not found for restore: {}", petId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("FAILED")
                            .message(e.getMessage())
                            .build());

        } catch (LockAcquisitionException e) {
            log.warn("Lock acquisition failed for pet restore: {}", petId);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("FAILED")
                            .message("Service temporarily busy, please try again")
                            .build());
        }
    }

    /**
     * Confirm pet sale (transition status from RESERVED to SOLD)
     * Called when order is confirmed/paid
     */
    @PostMapping("/pets/{petId}/confirm")
    public ResponseEntity<PetReservationResponse> confirmPetSold(
            @PathVariable UUID petId,
            @RequestParam(required = false) UUID orderId) {

        log.info("Received pet confirm sold request - petId: {}, orderId: {}", petId, orderId);

        try {
            petReservationService.confirmPetSold(petId);

            if (orderId != null) {
                reservationRepository.findByOrderIdAndItemTypeAndItemId(orderId, "PET", petId)
                        .ifPresent(r -> {
                            r.setStatus(ReservationStatus.CONFIRMED);
                            reservationRepository.save(r);
                        });
            }

            return ResponseEntity.ok(
                    PetReservationResponse.builder()
                            .petId(petId)
                            .status("SOLD")
                            .message("Pet status updated to SOLD successfully")
                            .build()
            );

        } catch (ResourceNotFoundException e) {
            log.warn("Pet not found for confirmation: {}", petId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("FAILED")
                            .message(e.getMessage())
                            .build());

        } catch (PetNotAvailableException e) {
            log.warn("Pet not in valid state for confirmation: {}", petId);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("FAILED")
                            .message(e.getMessage())
                            .build());

        } catch (LockAcquisitionException e) {
            log.warn("Lock acquisition failed for pet confirm: {}", petId);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(PetReservationResponse.builder()
                            .petId(petId)
                            .status("FAILED")
                            .message("Service temporarily busy, please try again")
                            .build());
        }
    }
    
    // Response DTOs
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReservationResponse {
        private String reservationId;
        private UUID productId;
        private Integer quantity;
        private String status;
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PetReservationResponse {
        private String reservationId;
        private UUID petId;
        private String status;
        private String message;
    }
}
