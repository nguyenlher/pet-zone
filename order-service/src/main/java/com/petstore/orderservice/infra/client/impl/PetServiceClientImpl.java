package com.petstore.orderservice.infra.client.impl;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.petstore.orderservice.api.dto.response.PetReservationResponse;
import com.petstore.orderservice.api.dto.response.StockReservationResponse;
import com.petstore.orderservice.domain.client.PetServiceClient;
import com.petstore.orderservice.domain.client.PetServiceClient.CatalogItem;
import com.petstore.orderservice.domain.exception.InsufficientStockException;
import com.petstore.orderservice.domain.exception.PetNotAvailableException;
import com.petstore.orderservice.domain.exception.ProductNotFoundException;
import com.petstore.orderservice.domain.model.enums.ItemType;
import com.petstore.orderservice.infra.client.dto.PetClientResponse;
import com.petstore.orderservice.infra.client.dto.ProductClientResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class PetServiceClientImpl implements PetServiceClient {
    
    @Qualifier("petRestClient")
    private final RestClient petRestClient;
    
    @Override
    public CatalogItem getPetById(UUID petId) {
        log.debug("Fetching pet data for id: {}", petId);
        
        PetClientResponse response = petRestClient.get()
                .uri("/private/pets/{petId}", petId)
                .retrieve()
                .body(PetClientResponse.class);

        if (response == null) {
            return null;
        }

        return new CatalogItem(
                response.getId(),
                response.getName(),
                response.getPrice(),
                ItemType.PET
        );
    }
    
    @Override
    public CatalogItem getProductById(UUID productId) {
        log.debug("Fetching product data for id: {}", productId);
        
        ProductClientResponse response = petRestClient.get()
                .uri("/private/products/{productId}", productId)
                .retrieve()
                .body(ProductClientResponse.class);

        if (response == null) {
            return null;
        }

        return new CatalogItem(
                response.getId(),
                response.getName(),
                response.getPrice(),
                ItemType.PRODUCT
        );
    }
    
    /**
     * Reserve stock for a product with orderId for idempotency
     * @throws InsufficientStockException if stock is not enough
     * @throws ProductNotFoundException if product not found
     */
    @Override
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

    @Override
    public void reserveStock(UUID productId, Integer quantity) {
        reserveStock(productId, quantity, null);
    }
    
    /**
     * Restore stock (compensating transaction)
     */
    @Override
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
    @Override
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

            boolean ok = response != null
                    && (Boolean.TRUE.equals(response.getSuccess()) || "RESERVED".equalsIgnoreCase(response.getStatus()));
            if (!ok) {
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

    @Override
    public void reservePet(UUID petId) {
        reservePet(petId, null);
    }

    /**
     * Restore pet availability (compensating transaction)
     * @param petId the pet identifier
     */
    @Override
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
