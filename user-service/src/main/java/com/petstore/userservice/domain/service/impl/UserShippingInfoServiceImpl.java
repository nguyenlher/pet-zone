package com.petstore.userservice.domain.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.petstore.userservice.domain.model.UserShippingInfo;
import com.petstore.userservice.domain.repository.UserShippingInfoRepository;
import com.petstore.userservice.domain.service.UserShippingInfoService;
import com.petstore.userservice.domain.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserShippingInfoServiceImpl implements UserShippingInfoService {
    private final UserShippingInfoRepository userShippingInfoRepository;

    @Override
    public UserShippingInfo createUserShippingInfo(UserShippingInfo shippingInfo) {
        UserShippingInfo created = UserShippingInfo.builder()
                .userId(shippingInfo.getUserId())
                .phoneNumber(shippingInfo.getPhoneNumber())
                .address(shippingInfo.getAddress())
                .city(shippingInfo.getCity())
                .isDefault(shippingInfo.isDefault())
                .build();

        UserShippingInfo saved = userShippingInfoRepository.save(created);
        log.info("UserShippingInfo saved to DB for User ID: {}", saved.getUserId());
        return saved;
    }

    @Override
    public UserShippingInfo updateUserShippingInfo(UserShippingInfo shippingInfo) {
        UserShippingInfo existing = userShippingInfoRepository.findById(shippingInfo.getId())
                .orElseThrow(() -> new ResourceNotFoundException("UserShippingInfo not found with ID: " + shippingInfo.getId()));

        UserShippingInfo updated = UserShippingInfo.builder()
                .id(existing.getId())
                .userId(shippingInfo.getUserId() != null ? shippingInfo.getUserId() : existing.getUserId())
                .phoneNumber(shippingInfo.getPhoneNumber() != null ? shippingInfo.getPhoneNumber() : existing.getPhoneNumber())
                .address(shippingInfo.getAddress() != null ? shippingInfo.getAddress() : existing.getAddress())
                .city(shippingInfo.getCity() != null ? shippingInfo.getCity() : existing.getCity())
                .isDefault(shippingInfo.isDefault())
                .createdAt(existing.getCreatedAt())
                .updatedAt(shippingInfo.getUpdatedAt() != null ? shippingInfo.getUpdatedAt() : existing.getUpdatedAt())
                .build();

        log.info("UserShippingInfo updated for User ID: {}", updated.getId());
        return userShippingInfoRepository.save(updated);
    }

    @Override
    public void deleteUserShippingInfo(UUID userShippingInfoId) {
        UserShippingInfo userShippingInfo = userShippingInfoRepository.findById(userShippingInfoId)
                .orElseThrow(() -> new ResourceNotFoundException("UserShippingInfo not found with ID: " + userShippingInfoId));

        log.info("UserShippingInfo deleted for User ID: {}", userShippingInfo.getUserId());
        userShippingInfoRepository.deleteById(userShippingInfoId);
    }
}
