package com.petstore.petservice.domain.service;

import java.util.List;
import java.util.UUID;

import com.petstore.petservice.domain.model.PetType;

public interface PetTypeService {
    PetType create(PetType petType);
    PetType update(UUID id, PetType petType);
    PetType getById(UUID id);
    List<PetType> getAll();
    List<PetType> getAllActive();
    void delete(UUID id);
}
