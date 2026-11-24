package com.petstore.petservice.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.petstore.petservice.domain.model.Breed;

public interface BreedRepository {
    Breed save(Breed breed);
    Optional<Breed> findById(UUID id);
    boolean existsById(UUID id);
    List<Breed> findAllByIdIn(List<UUID> ids);
    List<Breed> findAll();
    List<Breed> findByPetTypeId(UUID petTypeId);
    void deleteById(UUID id);
}
