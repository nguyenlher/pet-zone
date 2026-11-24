package com.petstore.userservice.domain.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.petstore.userservice.domain.model.User;

public interface UserService {

    record UpdateUserCommand(
            String firstName,
            String lastName,
            String avatarUrl,
            Boolean isActive
    ) {}

    record UpdateProfileCommand(
            String firstName,
            String lastName,
            String phone,
            String address,
            String avatarUrl
    ) {}

    record UserSummary(
            Long totalUsers,
            Long activeUsers,
            Long inactiveUsers,
            Long newUsersToday,
            Long newUsersThisWeek,
            Long newUsersThisMonth
    ) {}

    // User operations
    User createUser(String keycloakId, String email, String firstName, String lastName);
    User updateUser(String keycloakId, UpdateUserCommand command);
    User updateProfile(String keycloakId, UpdateProfileCommand command);
    User getProfile(String keycloakId);

    // Admin operations
    Page<User> getAllUsers(Pageable pageable);
    User getUserById(UUID userId);
    Page<User> searchUsers(String keyword, Pageable pageable);
    User updateUserById(UUID userId, UpdateUserCommand command);
    void deleteUser(UUID userId);
    UserSummary getUserStatistics();
}
