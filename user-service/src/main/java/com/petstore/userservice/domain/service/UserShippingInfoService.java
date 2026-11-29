package com.petstore.userservice.domain.service;

import java.util.UUID;

import com.petstore.userservice.domain.model.UserShippingInfo;

public interface UserShippingInfoService {
    UserShippingInfo createUserShippingInfo(UserShippingInfo shippingInfo);
    UserShippingInfo updateUserShippingInfo(UserShippingInfo shippingInfo);
    void deleteUserShippingInfo(UUID userShippingInfoId);
}
