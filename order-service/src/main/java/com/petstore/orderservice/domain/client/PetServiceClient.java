package com.petstore.orderservice.domain.client;

import java.util.UUID;

import com.petstore.orderservice.domain.model.enums.ItemType;

public interface PetServiceClient {

    record CatalogItem(UUID id, String name, double price, ItemType type) {}

    CatalogItem getPetById(UUID petId);
    CatalogItem getProductById(UUID productId);
    void reserveStock(UUID productId, Integer quantity, UUID orderId);
    void reserveStock(UUID productId, Integer quantity);
    void restoreStock(UUID productId, Integer quantity);
    void reservePet(UUID petId, UUID orderId);
    void reservePet(UUID petId);
    void restorePet(UUID petId);
}
