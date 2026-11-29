package com.petstore.petservice.domain.service;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.petstore.petservice.domain.model.Pet;
import com.petstore.petservice.domain.model.Pet3DModel;
import com.petstore.petservice.domain.model.enums.PetStatus;

public interface PetService {
    Pet create(Pet pet);
    Pet update(UUID id, Pet pet);
    Pet getById(UUID id);
    Page<Pet> getAll(Pageable pageable);
    Page<Pet> getByStatus(PetStatus status, Pageable pageable);
    Page<Pet> getPetsWithFilters(BigDecimal minPrice, BigDecimal maxPrice, PetStatus status, String keyword, Pageable pageable);
    void incrementViewCount(UUID id);
    void updateStatus(UUID id, PetStatus status);
    boolean checkAvailability(UUID id);
    void delete(UUID id);
    Pet3DModel save3DModel(Pet3DModel model3d);
}
