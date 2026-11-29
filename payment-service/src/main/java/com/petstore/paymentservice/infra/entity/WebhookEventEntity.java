package com.petstore.paymentservice.infra.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

@Entity
@Table(name = "webhook_events")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class WebhookEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    UUID id;

    @Column(name = "payment_id")
    UUID paymentId;

    @Column(name = "gateway_code", length = 50, nullable = false)
    String gatewayCode;

    @Column(name = "gateway_event_id", length = 100, nullable = false)
    String gatewayEventId;

    @Column(name = "event_type", length = 50)
    String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload_masked", columnDefinition = "jsonb", nullable = false)
    String rawPayloadMasked;

    @Column(name = "processing_status", length = 40, nullable = false)
    String processingStatus;

    @Column(name = "error_message", columnDefinition = "TEXT")
    String errorMessage;

    @Column(name = "received_at")
    LocalDateTime receivedAt;

    @Column(name = "processed_at")
    LocalDateTime processedAt;
}

