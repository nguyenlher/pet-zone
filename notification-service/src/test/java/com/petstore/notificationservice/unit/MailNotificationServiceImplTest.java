package com.petstore.notificationservice.unit;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.petstore.notificationservice.domain.client.UserClient;
import com.petstore.notificationservice.infra.integration.impl.MailNotificationServiceImpl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class MailNotificationServiceImplTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private UserClient userClient;

    private MailNotificationServiceImpl notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new MailNotificationServiceImpl(mailSender, userClient);
    }

    @Test
    @DisplayName("Should send email successfully when user and email exist")
    void sendPaymentSuccessNoti_Success() {
        UUID userId = UUID.randomUUID();
        UserClient.UserInfo userInfo = new UserClient.UserInfo(userId, "test@example.com", "John Doe");
        when(userClient.getUser(userId)).thenReturn(userInfo);

        notificationService.sendPaymentSuccessNoti(userId);

        ArgumentCaptor<SimpleMailMessage> messageCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(messageCaptor.capture());

        SimpleMailMessage sent = messageCaptor.getValue();
        assertArrayEquals(new String[]{"test@example.com"}, sent.getTo());
        assertEquals("Payment Confirmation", sent.getSubject());
        assertEquals("Your payment has been successfully processed!", sent.getText());
    }

    @Test
    @DisplayName("Should throw exception when user email is null")
    void sendPaymentSuccessNoti_UserNotFoundOrEmailNull_ThrowsException() {
        UUID userId = UUID.randomUUID();
        when(userClient.getUser(userId)).thenReturn(null);

        assertThrows(RuntimeException.class, () -> notificationService.sendPaymentSuccessNoti(userId));
    }
}
