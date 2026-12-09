package com.petstore.petservice.domain.service.impl;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.petservice.domain.model.Breed;
import com.petstore.petservice.domain.model.Pet;
import com.petstore.petservice.domain.model.Pet3DModel;
import com.petstore.petservice.domain.model.PetType;
import com.petstore.petservice.domain.model.enums.PetStatus;
import com.petstore.petservice.domain.repository.BreedRepository;
import com.petstore.petservice.domain.repository.Pet3DModelRepository;
import com.petstore.petservice.domain.repository.PetRepository;
import com.petstore.petservice.domain.repository.PetTypeRepository;
import com.petstore.petservice.domain.service.PetService;
import com.petstore.petservice.domain.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PetServiceImpl implements PetService {

    private final PetRepository petRepository;
    private final BreedRepository breedRepository;
    private final PetTypeRepository petTypeRepository;
    private final Pet3DModelRepository pet3DModelRepository;

    @Override
    @Transactional
    public Pet create(Pet pet) {
        if (pet.getBreedId() != null && !breedRepository.existsById(pet.getBreedId())) {
            throw new ResourceNotFoundException("Breed not found with id: " + pet.getBreedId());
        }

        Pet savedPet = petRepository.save(pet);
        enrichPetWithBreedAndType(savedPet);
        return savedPet;
    }

    @Override
    @CacheEvict(value = "pet:detail:v1", key = "#id")
    @Transactional
    public Pet update(UUID id, Pet pet) {
        Pet existingPet = petRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + id));

        if (pet.getBreedId() != null && !breedRepository.existsById(pet.getBreedId())) {
            throw new ResourceNotFoundException("Breed not found with id: " + pet.getBreedId());
        }

        if (pet.getName() != null) existingPet.setName(pet.getName());
        if (pet.getBreedId() != null) existingPet.setBreedId(pet.getBreedId());
        if (pet.getGender() != null) existingPet.setGender(pet.getGender());
        if (pet.getBirthDate() != null) existingPet.setBirthDate(pet.getBirthDate());
        if (pet.getWeight() != null) existingPet.setWeight(pet.getWeight());
        if (pet.getColors() != null) existingPet.setColors(pet.getColors());
        if (pet.getFurType() != null) existingPet.setFurType(pet.getFurType());
        if (pet.getHealthStatus() != null) existingPet.setHealthStatus(pet.getHealthStatus());
        if (pet.getVaccinated() != null) existingPet.setVaccinated(pet.getVaccinated());
        if (pet.getPrice() != null) existingPet.setPrice(pet.getPrice());
        if (pet.getDescription() != null) existingPet.setDescription(pet.getDescription());
        if (pet.getStatus() != null) existingPet.setStatus(pet.getStatus());

        Pet updatedPet = petRepository.save(existingPet);
        enrichPetWithBreedAndType(updatedPet);
        return updatedPet;
    }

    @Override
    @Cacheable(value = "pet:detail:v1", key = "#id", unless = "#result == null")
    @Transactional(readOnly = true)
    public Pet getById(UUID id) {
        Pet pet = petRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + id));
        enrichPetWithBreedAndType(pet);
        return pet;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Pet> getByStatus(PetStatus status, Pageable pageable) {
        Page<Pet> pets = petRepository.findByStatus(status, pageable);
        enrichPetsWithBreeds(pets.getContent());
        return pets;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Pet> getAll(Pageable pageable) {
        Page<Pet> pets = petRepository.findAll(pageable);
        enrichPetsWithBreeds(pets.getContent());
        return pets;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Pet> getPetsWithFilters(BigDecimal minPrice, BigDecimal maxPrice, PetStatus status, String keyword, Pageable pageable) {
        Page<Pet> pets = petRepository.findWithFilters(minPrice, maxPrice, status, keyword, pageable);
        enrichPetsWithBreeds(pets.getContent());
        return pets;
    }

    private void enrichPetsWithBreeds(List<Pet> pets) {
        if (pets == null || pets.isEmpty()) {
            return;
        }

        Set<UUID> breedIds = pets.stream()
                .map(Pet::getBreedId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, Breed> breedMap = new HashMap<>();
        if (!breedIds.isEmpty()) {
            List<Breed> breeds = breedRepository.findAllByIdIn(new ArrayList<>(breedIds));
            for (Breed breed : breeds) {
                breedMap.put(breed.getId(), breed);
            }
        }

        Set<UUID> petTypeIds = breedMap.values().stream()
                .map(Breed::getPetTypeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, String> petTypeNameMap = new HashMap<>();
        if (!petTypeIds.isEmpty()) {
            List<PetType> petTypes = petTypeRepository.findAll().stream()
                    .filter(pt -> petTypeIds.contains(pt.getId()))
                    .collect(Collectors.toList());
            for (PetType petType : petTypes) {
                petTypeNameMap.put(petType.getId(), petType.getName());
            }
        }

        for (Pet pet : pets) {
            Breed breed = breedMap.get(pet.getBreedId());
            if (breed != null) {
                pet.setBreedName(breed.getName());
                pet.setPetTypeId(breed.getPetTypeId());
                pet.setPetTypeName(petTypeNameMap.get(breed.getPetTypeId()));
            }
        }
    }

    private void enrichPetWithBreedAndType(Pet pet) {
        if (pet == null || pet.getBreedId() == null) {
            return;
        }
        Breed breed = breedRepository.findById(pet.getBreedId()).orElse(null);
        if (breed != null) {
            pet.setBreedName(breed.getName());
            pet.setPetTypeId(breed.getPetTypeId());
            if (breed.getPetTypeId() != null) {
                petTypeRepository.findById(breed.getPetTypeId())
                        .ifPresent(pt -> pet.setPetTypeName(pt.getName()));
            }
        }
    }

    @Override
    @Transactional
    public void incrementViewCount(UUID id) {
        if (!petRepository.existsById(id)) {
            throw new ResourceNotFoundException("Pet not found with id: " + id);
        }
        petRepository.incrementViewCount(id);
    }

    @Override
    @CacheEvict(value = "pet:detail:v1", key = "#id")
    @Transactional
    public void updateStatus(UUID id, PetStatus status) {
        Pet pet = petRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + id));

        pet.setStatus(status);
        petRepository.save(pet);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean checkAvailability(UUID id) {
        Pet pet = petRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + id));

        return pet.getStatus() == PetStatus.AVAILABLE;
    }

    @Override
    @CacheEvict(value = "pet:detail:v1", key = "#id")
    @Transactional
    public void delete(UUID id) {
        if (!petRepository.existsById(id)) {
            throw new ResourceNotFoundException("Pet not found with id: " + id);
        }
        petRepository.deleteById(id);
    }

    @Override
    @CacheEvict(value = "pet:detail:v1", key = "#model3d.petId")
    @Transactional
    public Pet3DModel save3DModel(Pet3DModel model3d) {
        petRepository.findById(model3d.getPetId())
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + model3d.getPetId()));

        Pet3DModel existingModel = pet3DModelRepository.findByPetId(model3d.getPetId()).orElse(null);
        if (existingModel != null) {
            existingModel.setModelUrl(model3d.getModelUrl());
            existingModel.setSourceImageUrl(model3d.getSourceImageUrl());
            return pet3DModelRepository.save(existingModel);
        } else {
            if (model3d.getCreatedAt() == null) {
                model3d.setCreatedAt(LocalDateTime.now());
            }
            return pet3DModelRepository.save(model3d);
        }
    }
}
