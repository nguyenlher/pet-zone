package com.petstore.petservice.infra.repository.impl;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.petstore.petservice.domain.model.Pet3DModel;
import com.petstore.petservice.domain.repository.Pet3DModelRepository;
import com.petstore.petservice.infra.mapper.Pet3DModelMapper;
import com.petstore.petservice.infra.repository.jpa.JpaPet3DModelRepository;
import com.petstore.petservice.infra.repository.jpa.JpaPetRepository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class Pet3DModelRepositoryImpl implements Pet3DModelRepository {

    private final JpaPet3DModelRepository jpaPet3DModelRepository;
    private final JpaPetRepository jpaPetRepository;
    private final Pet3DModelMapper pet3DModelMapper;

    @Override
    public Pet3DModel save(Pet3DModel pet3DModel) {
        var entity = pet3DModelMapper.toEntity(pet3DModel);
        if (pet3DModel.getPetId() != null) {
            jpaPetRepository.findById(pet3DModel.getPetId()).ifPresent(entity::setPet);
        }
        var savedEntity = jpaPet3DModelRepository.save(entity);
        return pet3DModelMapper.toDomain(savedEntity);
    }

    @Override
    public Optional<Pet3DModel> findById(UUID id) {
        return jpaPet3DModelRepository.findById(id).map(pet3DModelMapper::toDomain);
    }

    @Override
    public Optional<Pet3DModel> findByPetId(UUID petId) {
        return jpaPet3DModelRepository.findByPetId(petId).map(pet3DModelMapper::toDomain);
    }

    @Override
    public void deleteById(UUID id) {
        jpaPet3DModelRepository.deleteById(id);
    }
}
