package com.petstore.userservice.domain.service.impl;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.userservice.domain.client.KeycloakClient;
import com.petstore.userservice.domain.model.User;
import com.petstore.userservice.domain.model.UserShippingInfo;
import com.petstore.userservice.domain.repository.UserRepository;
import com.petstore.userservice.domain.repository.UserShippingInfoRepository;
import com.petstore.userservice.domain.service.UserService;
import com.petstore.userservice.domain.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserServiceImpl implements UserService {
    private final UserRepository userRepository;
    private final UserShippingInfoRepository userShippingInfoRepository;
    private final KeycloakClient keycloakClient;

    @Override
    public User createUser(String keycloakId, String email, String firstName, String lastName) {
        User user = User.builder()
                .keycloakId(keycloakId)
                .email(email)
                .firstName(firstName)
                .lastName(lastName)
                .isActive(true)
                .createdAt(LocalDateTime.now())
                .build();

        User savedUser = userRepository.save(user);
        log.info("User saved to DB with Keycloak ID: {}", keycloakId);
        return savedUser;
    }

    @Override
    public User updateUser(String keycloakId, UpdateUserCommand command) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with keycloakId: " + keycloakId));

        if (command.firstName() != null) {
            user.setFirstName(command.firstName());
        }
        if (command.lastName() != null) {
            user.setLastName(command.lastName());
        }
        if (command.avatarUrl() != null) {
            user.setAvatarUrl(command.avatarUrl());
        }

        user.setUpdatedAt(LocalDateTime.now());
        User savedUser = userRepository.save(user);
        log.info("User updated with Keycloak ID: {}", keycloakId);
        return savedUser;
    }

    @Override
    @Transactional
    public User updateProfile(String keycloakId, UpdateProfileCommand command) {
        log.info("Updating profile for keycloakId: {}", keycloakId);

        // 1. Find user
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with keycloakId: " + keycloakId));

        // 2. Update User table (firstName, lastName, avatarUrl)
        boolean userUpdated = false;
        if (command.firstName() != null && !command.firstName().equals(user.getFirstName())) {
            user.setFirstName(command.firstName());
            userUpdated = true;
        }
        if (command.lastName() != null && !command.lastName().equals(user.getLastName())) {
            user.setLastName(command.lastName());
            userUpdated = true;
        }
        if (command.avatarUrl() != null && !command.avatarUrl().equals(user.getAvatarUrl())) {
            user.setAvatarUrl(command.avatarUrl());
            userUpdated = true;
        }

        if (userUpdated) {
            user.setUpdatedAt(LocalDateTime.now());
            user = userRepository.save(user);
            log.info("User table updated for userId: {}", user.getId());
        }

        // 3. Update UserShippingInfo (phone, address) - find or create default shipping info
        if (command.phone() != null || command.address() != null) {
            UserShippingInfo shippingInfo = userShippingInfoRepository.findDefaultByUserId(user.getId())
                    .orElse(UserShippingInfo.builder()
                            .userId(user.getId())
                            .isDefault(true)
                            .createdAt(LocalDateTime.now())
                            .build());

            if (command.phone() != null) {
                shippingInfo.setPhoneNumber(command.phone());
            }
            if (command.address() != null) {
                shippingInfo.setAddress(command.address());
            }
            shippingInfo.setUpdatedAt(LocalDateTime.now());

            userShippingInfoRepository.save(shippingInfo);
            log.info("Shipping info updated for userId: {}", user.getId());
        }

        // 4. Update Keycloak (firstName, lastName)
        if (userUpdated && (command.firstName() != null || command.lastName() != null)) {
            try {
                keycloakClient.updateUserInKeycloak(
                        keycloakId,
                        command.firstName() != null ? command.firstName() : user.getFirstName(),
                        command.lastName() != null ? command.lastName() : user.getLastName()
                );
                log.info("Keycloak updated for keycloakId: {}", keycloakId);
            } catch (Exception e) {
                log.error("Failed to update Keycloak for keycloakId: {}, error: {}", keycloakId, e.getMessage());
                // Continue even if Keycloak update fails
            }
        }

        return user;
    }

    @Override
    public User getProfile(String keycloakId) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with keycloakId: " + keycloakId));

        return User.builder()
                .id(user.getId())
                .keycloakId(user.getKeycloakId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .avatarUrl(user.getAvatarUrl())
                .isActive(user.getIsActive())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }

    // ==================== ADMIN OPERATIONS ====================

    @Override
    public Page<User> getAllUsers(Pageable pageable) {
        log.info("Fetching all users with pagination: {}", pageable);
        return userRepository.findAll(pageable);
    }

    @Override
    public User getUserById(UUID userId) {
        log.info("Fetching user by ID: {}", userId);
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));
    }

    @Override
    public Page<User> searchUsers(String keyword, Pageable pageable) {
        log.info("Searching users with keyword: {}", keyword);
        return userRepository.searchByKeyword(keyword, pageable);
    }

    @Override
    public User updateUserById(UUID userId, UpdateUserCommand command) {
        log.info("Updating user by ID: {}", userId);
        log.info("Request data - firstName: {}, lastName: {}, avatarUrl: {}, isActive: {}",
                command.firstName(), command.lastName(), command.avatarUrl(), command.isActive());
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));

        if (command.firstName() != null) {
            user.setFirstName(command.firstName());
        }
        if (command.lastName() != null) {
            user.setLastName(command.lastName());
        }
        if (command.avatarUrl() != null) {
            user.setAvatarUrl(command.avatarUrl());
        }
        if (command.isActive() != null) {
            log.info("Updating isActive from {} to {}", user.getIsActive(), command.isActive());
            user.setIsActive(command.isActive());

            // Sync with Keycloak: update enabled status
            try {
                keycloakClient.updateUserEnabledStatus(user.getKeycloakId(), command.isActive());
                log.info("Successfully synced isActive status to Keycloak for user: {}", userId);
            } catch (Exception ex) {
                log.error("Failed to sync isActive status to Keycloak for user: {}. Error: {}", userId, ex.getMessage());
                // Continue with database update even if Keycloak sync fails
            }
        }
        user.setUpdatedAt(LocalDateTime.now());

        User savedUser = userRepository.save(user);
        log.info("User updated successfully. New isActive: {}", savedUser.getIsActive());
        return savedUser;
    }

    @Override
    public void deleteUser(UUID userId) {
        log.info("Deleting user by ID: {}", userId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));

        // Delete from Keycloak first
        try {
            keycloakClient.deleteUser(user.getKeycloakId());
            log.info("Successfully deleted user from Keycloak: {}", userId);
        } catch (Exception ex) {
            log.error("Failed to delete user from Keycloak: {}. Error: {}", userId, ex.getMessage());
            throw ex;
        }

        // Delete from database after successful Keycloak deletion
        userRepository.delete(user);
        log.info("User deleted successfully from database: {}", userId);
    }

    @Override
    public UserSummary getUserStatistics() {
        log.info("Calculating user statistics");

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfToday = now.toLocalDate().atStartOfDay();
        LocalDateTime startOfWeek = now.minusWeeks(1);
        LocalDateTime startOfMonth = now.minusMonths(1);

        Long totalUsers = userRepository.count();
        Long activeUsers = userRepository.countByIsActive(true);
        Long inactiveUsers = userRepository.countByIsActive(false);
        Long newUsersToday = userRepository.countByCreatedAtAfter(startOfToday);
        Long newUsersThisWeek = userRepository.countByCreatedAtAfter(startOfWeek);
        Long newUsersThisMonth = userRepository.countByCreatedAtAfter(startOfMonth);

        return new UserSummary(
                totalUsers,
                activeUsers,
                inactiveUsers,
                newUsersToday,
                newUsersThisWeek,
                newUsersThisMonth
        );
    }
}
