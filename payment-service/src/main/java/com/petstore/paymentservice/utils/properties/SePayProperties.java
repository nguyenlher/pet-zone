package com.petstore.paymentservice.utils.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "sepay")
@Getter
@Setter
public class SePayProperties {
    private String accountNumber;
    private String bankCode;
    private String accountName;
    private String webhookSecret;
    private String qrTemplate;
    private String contentPrefix;
    private String qrBaseUrl;
}
