package com.petstore.orderservice.domain.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.orderservice.domain.model.Order;
import com.petstore.orderservice.domain.publisher.OrderPublisher;
import com.petstore.orderservice.domain.repository.OrderRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Handles database transaction boundaries for Order persistence and Outbox event creation.
 * Keeps network I/O outside of transaction while ensuring Order and Outbox record are committed atomically.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderPersistenceService {

    private final OrderRepository orderRepository;
    private final OrderPublisher orderPublisher;

    @Transactional
    public Order saveOrder(Order order) {
        log.debug("Persisting order to database in isolated transaction for userId: {}", order.getUserId());
        return orderRepository.save(order);
    }

    @Transactional
    public Order saveOrderAndRecordOutbox(Order order) {
        log.debug("Persisting order and recording outbox event atomically for userId: {}", order.getUserId());
        Order saved = orderRepository.save(order);
        orderPublisher.publishOrderCreated(saved);
        return saved;
    }
}

