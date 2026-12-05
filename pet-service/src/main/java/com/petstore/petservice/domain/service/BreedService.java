package com.petstore.petservice.domain.service;

import java.util.List;
import java.util.UUID;

import com.petstore.petservice.domain.model.Breed;

public interface BreedService {
    Breed create(Breed breed);
    Breed update(UUID id, Breed breed);
    Breed getById(UUID id);
    List<Breed> getByPetTypeId(UUID petTypeId);
    List<Breed> getAll();
    void delete(UUID id);
}
