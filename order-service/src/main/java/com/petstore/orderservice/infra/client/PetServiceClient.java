package com.petstore.orderservice.infra.client;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.petstore.orderservice.api.dto.PetDTO;
import com.petstore.orderservice.api.dto.ProductDTO;
import com.petstore.orderservice.api.dto.response.PetReservationResponse;
import com.petstore.orderservice.api.dto.response.StockReservationResponse;
import com.petstore.orderservice.exception.InsufficientStockException;
import com.petstore.orderservice.exception.PetNotAvailableException;
import com.petstore.orderservice.exception.ProductNotFoundException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class PetServiceClient {
    
    @Qualifier("petRestClient")
    private final RestClient petRestClient;
    
    public PetDTO getPetById(UUID petId) {
        log.debug("Fetching pet data for id: {}", petId);
        
        return petRestClient.get()
                .uri("/private/pets/{petId}", petId)
                .retrieve()
                .body(PetDTO.class);
    }
    
    public ProductDTO getProductById(UUID productId) {
        log.debug("Fetching product data for id: {}", productId);
        
        return petRestClient.get()
                .uri("/private/products/{productId}", productId)
                .retrieve()
                .body(ProductDTO.class);
    }
    
    /**
     * Reserve stock for a product with orderId for idempotency
     * @throws InsufficientStockException if stock is not enough
     * @throws ProductNotFoundException if product not found
     */
    public void reserveStock(UUID productId, Integer quantity, UUID orderId) {
        log.info("Reserving stock - productId: {}, quantity: {}, orderId: {}", productId, quantity, orderId);
        
        try {
            String uri = "/private/stock/products/{productId}/reserve?quantity={quantity}";
            if (orderId != null) {
                uri += "&orderId=" + orderId;
            }

            StockReservationResponse response = petRestClient.post()
                    .uri(uri, productId, quantity)
                    .retrieve()
                    .onStatus(
                        status -> status.value() == 409, // CONFLICT
                        (req, res) -> {
                            throw new InsufficientStockException("Insufficient stock for product: " + productId);
                        }
                    )
                    .onStatus(
                        status -> status.value() == 404, // NOT FOUND
                        (req, res) -> {
                            throw new ProductNotFoundException("Product not found: " + productId);
                        }
                    )
                    .onStatus(
                        HttpStatusCode::is5xxServerError,
                        (req, res) -> {
                            throw new RuntimeException("Pet service unavailable");
                        }
                    )
                    .body(StockReservationResponse.class);
            
            if (response == null || !response.isSuccess()) {
                throw new RuntimeException("Failed to reserve stock: " + 
                                           (response != null ? response.getMessage() : "Unknown error"));
            }
            
            log.info("Successfully reserved stock - productId: {}, quantity: {}, orderId: {}", productId, quantity, orderId);
            
        } catch (InsufficientStockException | ProductNotFoundException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error reserving stock for product: {}", productId, e);
            throw new RuntimeException("Failed to reserve stock", e);
        }
    }

    public void reserveStock(UUID productId, Integer quantity) {
        reserveStock(productId, quantity, null);
    }
    
    /**
     * Restore stock (compensating transaction)
     */
    public void restoreStock(UUID productId, Integer quantity) {
        log.info("Restoring stock - productId: {}, quantity: {}", productId, quantity);
        
        try {
            petRestClient.post()
                    .uri("/private/stock/products/{productId}/restore?quantity={quantity}", 
                         productId, quantity)
                    .retrieve()
                    .toBodilessEntity();
            
            log.info("Successfully restored stock - productId: {}, quantity: {}", productId, quantity);
            
        } catch (Exception e) {
            log.error("Failed to restore stock for product: {}", productId, e);
        }
    }

    /**
     * Reserve a pet for an order with orderId for idempotency
     * @param petId the pet identifier
     * @param orderId the order identifier
     * @throws PetNotAvailableException if pet is not available
     * @throws RuntimeException if pet service is unavailable
     */
    public void reservePet(UUID petId, UUID orderId) {
        log.info("Reserving pet - petId: {}, orderId: {}", petId, orderId);

        try {
            String uri = "/private/stock/pets/{petId}/reserve";
            if (orderId != null) {
                uri += "?orderId=" + orderId;
            }

            PetReservationResponse response = petRestClient.post()
                    .uri(uri, petId)
                    .retrieve()
                    .onStatus(
                        status -> status.value() == 409, // CONFLICT
                        (req, res) -> {
                            throw new PetNotAvailableException("Pet is not available for purchase: " + petId);
                        }
                    )
                    .onStatus(
                        status -> status.value() == 404, // NOT FOUND
                        (req, res) -> {
                            throw new PetNotAvailableException("Pet not found: " + petId);
                        }
                    )
                    .onStatus(
                        HttpStatusCode::is5xxServerError,
                        (req, res) -> {
                            throw new RuntimeException("Pet service unavailable");
                        }
                    )
                    .body(PetReservationResponse.class);

            if (response == null || !response.isSuccess()) {
                throw new RuntimeException("Failed to reserve pet: " +
                        (response != null ? response.getMessage() : "Unknown error"));
            }

            log.info("Successfully reserved pet - petId: {}, orderId: {}", petId, orderId);

        } catch (PetNotAvailableException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error reserving pet: {}", petId, e);
            throw new RuntimeException("Failed to reserve pet", e);
        }
    }

    public void reservePet(UUID petId) {
        reservePet(petId, null);
    }

    /**
     * Restore pet availability (compensating transaction)
     * @param petId the pet identifier
     */
    public void restorePet(UUID petId) {
        log.info("Restoring pet - petId: {}", petId);

        try {
            petRestClient.post()
                    .uri("/private/stock/pets/{petId}/restore", petId)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Successfully restored pet - petId: {}", petId);

        } catch (Exception e) {
            log.error("Failed to restore pet: {}", petId, e);
        }
    }
}
