package com.petstore.petservice.domain.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.petservice.domain.model.Breed;
import com.petstore.petservice.domain.repository.BreedRepository;
import com.petstore.petservice.domain.repository.PetTypeRepository;
import com.petstore.petservice.domain.service.BreedService;
import com.petstore.petservice.domain.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BreedServiceImpl implements BreedService {

    private final BreedRepository breedRepository;
    private final PetTypeRepository petTypeRepository;

    @Override
    @Caching(evict = {
            @CacheEvict(value = "breed:all:v1", allEntries = true),
            @CacheEvict(value = "breed:by-type:v1", allEntries = true)
    })
    @Transactional
    public Breed create(Breed breed) {
        if (!petTypeRepository.existsById(breed.getPetTypeId())) {
            throw new ResourceNotFoundException("Pet type not found with id: " + breed.getPetTypeId());
        }
        breed.setIsActive(true);
        return breedRepository.save(breed);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(value = "breed:all:v1", allEntries = true),
            @CacheEvict(value = "breed:by-type:v1", allEntries = true),
            @CacheEvict(value = "breed:detail:v1", key = "#id"),
            // Pet detail embeds breed name, so a rename must drop cached detail too.
            @CacheEvict(value = "pet:detail:v1", allEntries = true)
    })
    @Transactional
    public Breed update(UUID id, Breed breed) {
        Breed existingBreed = breedRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Breed not found with id: " + id));

        if (breed.getName() != null) existingBreed.setName(breed.getName());
        if (breed.getDescription() != null) existingBreed.setDescription(breed.getDescription());
        if (breed.getPetTypeId() != null) {
            if (!petTypeRepository.existsById(breed.getPetTypeId())) {
                throw new ResourceNotFoundException("Pet type not found with id: " + breed.getPetTypeId());
            }
            existingBreed.setPetTypeId(breed.getPetTypeId());
        }
        if (breed.getIsActive() != null) existingBreed.setIsActive(breed.getIsActive());
        if (breed.getImageUrl() != null) existingBreed.setImageUrl(breed.getImageUrl());

        return breedRepository.save(existingBreed);
    }

    @Override
    @Cacheable(value = "breed:detail:v1", key = "#id", unless = "#result == null")
    @Transactional(readOnly = true)
    public Breed getById(UUID id) {
        return breedRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Breed not found with id: " + id));
    }

    @Override
    @Cacheable(value = "breed:by-type:v1", key = "#petTypeId", unless = "#result == null")
    @Transactional(readOnly = true)
    public List<Breed> getByPetTypeId(UUID petTypeId) {
        return breedRepository.findByPetTypeId(petTypeId);
    }

    @Override
    @Cacheable(value = "breed:all:v1", key = "'all'", unless = "#result == null")
    @Transactional(readOnly = true)
    public List<Breed> getAll() {
        return breedRepository.findAll();
    }

    @Override
    @Caching(evict = {
            @CacheEvict(value = "breed:all:v1", allEntries = true),
            @CacheEvict(value = "breed:by-type:v1", allEntries = true),
            @CacheEvict(value = "breed:detail:v1", key = "#id"),
            @CacheEvict(value = "pet:detail:v1", allEntries = true)
    })
    @Transactional
    public void delete(UUID id) {
        if (!breedRepository.existsById(id)) {
            throw new ResourceNotFoundException("Breed not found with id: " + id);
        }
        breedRepository.deleteById(id);
    }
}
