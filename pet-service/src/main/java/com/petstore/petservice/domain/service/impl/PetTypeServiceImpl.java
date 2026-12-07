package com.petstore.petservice.domain.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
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
    @Caching(evict = {
            @CacheEvict(value = "pet-type:all:v1", allEntries = true),
            @CacheEvict(value = "pet-type:active:v1", allEntries = true)
    })
    @Transactional
    public PetType create(PetType petType) {
        petType.setIsActive(true);
        return petTypeRepository.save(petType);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(value = "pet-type:all:v1", allEntries = true),
            @CacheEvict(value = "pet-type:active:v1", allEntries = true),
            @CacheEvict(value = "pet-type:detail:v1", key = "#id"),
            // Pet detail embeds pet type name, so a rename must drop cached detail too.
            @CacheEvict(value = "pet:detail:v1", allEntries = true)
    })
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
    @Cacheable(value = "pet-type:detail:v1", key = "#id", unless = "#result == null")
    @Transactional(readOnly = true)
    public PetType getById(UUID id) {
        return petTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet type not found with id: " + id));
    }

    @Override
    @Cacheable(value = "pet-type:all:v1", key = "'all'", unless = "#result == null")
    @Transactional(readOnly = true)
    public List<PetType> getAll() {
        return petTypeRepository.findAll();
    }

    @Override
    @Cacheable(value = "pet-type:active:v1", key = "'active'", unless = "#result == null")
    @Transactional(readOnly = true)
    public List<PetType> getAllActive() {
        return petTypeRepository.findByIsActiveTrue();
    }

    @Override
    @Caching(evict = {
            @CacheEvict(value = "pet-type:all:v1", allEntries = true),
            @CacheEvict(value = "pet-type:active:v1", allEntries = true),
            @CacheEvict(value = "pet-type:detail:v1", key = "#id"),
            @CacheEvict(value = "pet:detail:v1", allEntries = true)
    })
    @Transactional
    public void delete(UUID id) {
        if (!petTypeRepository.existsById(id)) {
            throw new ResourceNotFoundException("Pet type not found with id: " + id);
        }
        petTypeRepository.deleteById(id);
    }
}
