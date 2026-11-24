package com.petstore.orderservice.infra.client.impl;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.petstore.orderservice.api.dto.response.UserProfileIdResponse;
import com.petstore.orderservice.domain.client.UserClient;
import com.petstore.orderservice.domain.client.UserClient.UserInfo;
import com.petstore.orderservice.infra.client.dto.UserClientResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserClientImpl implements UserClient {

    @Qualifier("userRestClient")
    private final RestClient userRestClient;

    /**
     * Resolves the internal application user id (user-service DB UUID) using the same Bearer token
     * the client used for order-service. Checkout stores orders under this id, not Keycloak {@code sub}.
     */
    @Override
    public UUID getInternalUserIdFromBearer(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            return null;
        }
        try {
            UserProfileIdResponse body = userRestClient.get()
                    .uri("/me/profile")
                    .header("Authorization", authorizationHeader)
                    .retrieve()
                    .body(UserProfileIdResponse.class);
            return body != null ? body.getId() : null;
        } catch (Exception e) {
            log.error("Failed to resolve internal user id from /me/profile", e);
            return null;
        }
    }

    @Override
    public UserInfo getUserById(UUID userId) {
        if (userId == null) {
            return null;
        }
        try {
            UserClientResponse response = userRestClient.get()
                    .uri("/public/users/{userId}", userId)
                    .retrieve()
                    .body(UserClientResponse.class);

            if (response == null) {
                return null;
            }

            return new UserInfo(
                    response.getId(),
                    response.getEmail(),
                    response.getFirstName(),
                    response.getLastName(),
                    response.getAvatarUrl()
            );
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound e) {
            log.warn("User not found with id: {}", userId);
            return null;
        } catch (Exception e) {
            log.error("Failed to get user by id: {}", userId, e);
            // Return null instead of throwing exception to avoid breaking order listing
            return null;
        }
    }
}
