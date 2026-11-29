package com.petstore.userservice.unit.api.rest.publ;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.petstore.userservice.api.rest.publ.AuthPublicApi;
import com.petstore.userservice.api.dto.request.RegisterRequest;
import com.petstore.userservice.api.dto.response.MessageResponse;
import com.petstore.userservice.domain.client.KeycloakClient;
import com.petstore.userservice.domain.exception.CaptchaValidationException;
import com.petstore.userservice.infra.integration.captcha.CaptchaService;
import com.petstore.userservice.infra.mapper.AuthMapper;

import jakarta.servlet.http.HttpServletRequest;

class AuthPublicApiTest {

    private KeycloakClient keycloakClient;
    private CaptchaService captchaService;
    private AuthMapper authMapper;
    private AuthPublicApi controller;
    private HttpServletRequest httpRequest;

    @BeforeEach
    void setUp() {
        keycloakClient = mock(KeycloakClient.class);
        captchaService = mock(CaptchaService.class);
        authMapper = mock(AuthMapper.class);
        controller = new AuthPublicApi(keycloakClient, captchaService, authMapper);
        httpRequest = mock(HttpServletRequest.class);
    }

    @Test
    @DisplayName("Should successfully register when captcha verification passes")
    void shouldRegisterSuccessfullyWhenCaptchaPasses() {
        RegisterRequest request = RegisterRequest.builder()
                .email("test@example.com")
                .password("password123")
                .firstName("John")
                .lastName("Doe")
                .captchaToken("valid-token")
                .build();

        when(httpRequest.getHeader("X-Forwarded-For")).thenReturn("203.0.113.195");
        when(captchaService.verify(eq("valid-token"), eq("203.0.113.195"))).thenReturn(true);

        ResponseEntity<MessageResponse> response = controller.register(request, httpRequest);

        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        verify(keycloakClient).register(any(KeycloakClient.KeycloakRegisterRequest.class));
    }

    @Test
    @DisplayName("Should throw CaptchaValidationException when captcha verification fails")
    void shouldThrowExceptionWhenCaptchaFails() {
        RegisterRequest request = RegisterRequest.builder()
                .email("bot@spam.com")
                .password("password123")
                .firstName("Bad")
                .lastName("Bot")
                .captchaToken("fake-token")
                .build();

        when(httpRequest.getRemoteAddr()).thenReturn("192.168.1.100");
        when(captchaService.verify(eq("fake-token"), eq("192.168.1.100"))).thenReturn(false);

        CaptchaValidationException ex = assertThrows(CaptchaValidationException.class, () -> {
            controller.register(request, httpRequest);
        });

        assertTrue(ex.getMessage().contains("Captcha"));
        verify(keycloakClient, never()).register(any());
    }

    @Test
    @DisplayName("Should successfully login when captcha verification passes")
    void shouldLoginSuccessfullyWhenCaptchaPasses() {
        com.petstore.userservice.api.dto.request.LoginRequest request = 
                com.petstore.userservice.api.dto.request.LoginRequest.builder()
                        .email("admin@petzone.com")
                        .password("admin123")
                        .captchaToken("valid-token")
                        .build();

        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(captchaService.verify(eq("valid-token"), eq("127.0.0.1"))).thenReturn(true);
        when(keycloakClient.login(any(KeycloakClient.KeycloakLoginRequest.class))).thenReturn(java.util.Map.of("access_token", "jwt-token"));
        when(authMapper.toAuthResponse(any())).thenReturn(new com.petstore.userservice.api.dto.response.AuthResponse());

        ResponseEntity<com.petstore.userservice.api.dto.response.AuthResponse> response = 
                controller.login(request, httpRequest);

        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(keycloakClient).login(any(KeycloakClient.KeycloakLoginRequest.class));
    }

    @Test
    @DisplayName("Should throw CaptchaValidationException on login when captcha fails")
    void shouldThrowExceptionOnLoginWhenCaptchaFails() {
        com.petstore.userservice.api.dto.request.LoginRequest request = 
                com.petstore.userservice.api.dto.request.LoginRequest.builder()
                        .email("admin@petzone.com")
                        .password("admin123")
                        .captchaToken("invalid-token")
                        .build();

        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(captchaService.verify(eq("invalid-token"), eq("127.0.0.1"))).thenReturn(false);

        assertThrows(CaptchaValidationException.class, () -> {
            controller.login(request, httpRequest);
        });
        verify(keycloakClient, never()).login(any());
    }

    @Test
    @DisplayName("Should successfully send forgot password email when captcha passes")
    void shouldForgotPasswordSuccessfullyWhenCaptchaPasses() {
        com.petstore.userservice.api.dto.request.ForgotPasswordRequest request = 
                com.petstore.userservice.api.dto.request.ForgotPasswordRequest.builder()
                        .email("user@petzone.com")
                        .captchaToken("valid-token")
                        .build();

        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(captchaService.verify(eq("valid-token"), eq("127.0.0.1"))).thenReturn(true);

        ResponseEntity<MessageResponse> response = controller.forgotPassword(request, httpRequest);

        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(keycloakClient).forgotPassword(eq("user@petzone.com"));
    }
}
