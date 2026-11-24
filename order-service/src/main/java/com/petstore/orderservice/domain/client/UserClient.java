package com.petstore.orderservice.domain.client;

import java.util.UUID;

public interface UserClient {

    record UserInfo(UUID id, String email, String firstName, String lastName, String avatarUrl) {}

    UUID getInternalUserIdFromBearer(String authorizationHeader);
    UserInfo getUserById(UUID userId);
}
