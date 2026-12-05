package com.petstore.petservice.domain.repository;

import java.util.Optional;
import java.util.UUID;

import com.petstore.petservice.domain.model.Pet3DModel;

public interface Pet3DModelRepository {
    Pet3DModel save(Pet3DModel pet3DModel);
    Optional<Pet3DModel> findById(UUID id);
    Optional<Pet3DModel> findByPetId(UUID petId);
    void deleteById(UUID id);
}
