package com.petstore.petservice.domain.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.petservice.domain.model.PetType;
import com.petstore.petservice.domain.repository.PetTypeRepository;
import com.petstore.petservice.domain.service.PetTypeService;
import com.petstore.petservice.domain.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PetTypeServiceImpl implements PetTypeService {

    private final PetTypeRepository petTypeRepository;

    @Override
    @Transactional
    public PetType create(PetType petType) {
        petType.setIsActive(true);
        return petTypeRepository.save(petType);
    }

    @Override
    @Transactional
    public PetType update(UUID id, PetType petType) {
        PetType existingPetType = petTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet type not found with id: " + id));

        if (petType.getName() != null) existingPetType.setName(petType.getName());
        if (petType.getDescription() != null) existingPetType.setDescription(petType.getDescription());
        if (petType.getIconUrl() != null) existingPetType.setIconUrl(petType.getIconUrl());
        if (petType.getIsActive() != null) existingPetType.setIsActive(petType.getIsActive());
        if (petType.getDisplayOrder() != null) existingPetType.setDisplayOrder(petType.getDisplayOrder());

        return petTypeRepository.save(existingPetType);
    }

    @Override
    @Transactional(readOnly = true)
    public PetType getById(UUID id) {
        return petTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet type not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PetType> getAll() {
        return petTypeRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PetType> getAllActive() {
        return petTypeRepository.findByIsActiveTrue();
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        if (!petTypeRepository.existsById(id)) {
            throw new ResourceNotFoundException("Pet type not found with id: " + id);
        }
        petTypeRepository.deleteById(id);
    }
}
