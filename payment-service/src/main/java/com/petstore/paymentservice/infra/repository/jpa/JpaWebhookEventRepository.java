package com.petstore.paymentservice.infra.repository.jpa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.petstore.paymentservice.infra.entity.WebhookEventEntity;

@Repository
public interface JpaWebhookEventRepository extends JpaRepository<WebhookEventEntity, UUID> {
    Optional<WebhookEventEntity> findByGatewayCodeAndGatewayEventId(String gatewayCode, String gatewayEventId);
}

