package com.petstore.notificationservice.infra.integration.impl;

import java.util.UUID;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.petstore.notificationservice.domain.client.UserClient;
import com.petstore.notificationservice.domain.client.UserClient.UserInfo;
import com.petstore.notificationservice.domain.service.NotificationService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MailNotificationServiceImpl implements NotificationService {
    private final JavaMailSender mailSender;
    private final UserClient userClient;

    @Override
    public void sendPaymentSuccessNoti(UUID userId) {
        UserInfo user = userClient.getUser(userId);

        if (user == null || user.email() == null) {
            throw new RuntimeException("User email not found");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("noreply@petstore.com");
        message.setTo(user.email());
        message.setSubject("Payment Confirmation");
        message.setText("Your payment has been successfully processed!");
        mailSender.send(message);
    }
}
