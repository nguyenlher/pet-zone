package com.petstore.userservice.domain.client;

import java.util.Map;

public interface KeycloakClient {

    record KeycloakRegisterRequest(
            String email,
            String password,
            String firstName,
            String lastName
    ) {}

    record KeycloakLoginRequest(
            String email,
            String password
    ) {}

    record KeycloakResetPasswordRequest(
            String newPassword
    ) {}

    void register(KeycloakRegisterRequest request);

    Map<String, Object> login(KeycloakLoginRequest request);

    void logout(String refreshToken);

    void forgotPassword(String email);

    void resetPassword(String keycloakId, KeycloakResetPasswordRequest request);

    Map<String, Object> refreshToken(String refreshToken);

    void updateUserInKeycloak(String keycloakId, String firstName, String lastName);

    void updateUserEnabledStatus(String keycloakId, Boolean isActive);

    void deleteUser(String keycloakId);
}
