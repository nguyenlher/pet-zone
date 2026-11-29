package com.petstore.petservice.infra.repository.impl;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Repository;

import com.petstore.petservice.domain.model.Breed;
import com.petstore.petservice.domain.repository.BreedRepository;
import com.petstore.petservice.infra.mapper.BreedMapper;
import com.petstore.petservice.infra.repository.jpa.JpaBreedRepository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class BreedRepositoryImpl implements BreedRepository {

    private final JpaBreedRepository jpaBreedRepository;
    private final BreedMapper breedMapper;

    @Override
    public Breed save(Breed breed) {
        var entity = breedMapper.toEntity(breed);
        var savedEntity = jpaBreedRepository.save(entity);
        return breedMapper.toDomain(savedEntity);
    }

    @Override
    public Optional<Breed> findById(UUID id) {
        return jpaBreedRepository.findById(id)
                .map(breedMapper::toDomain);
    }

    @Override
    public boolean existsById(UUID id) {
        return jpaBreedRepository.existsById(id);
    }

    @Override
    public List<Breed> findAllByIdIn(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return jpaBreedRepository.findAllById(ids).stream()
                .map(breedMapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<Breed> findAll() {
        return jpaBreedRepository.findAll().stream()
                .map(breedMapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<Breed> findByPetTypeId(UUID petTypeId) {
        return jpaBreedRepository.findByPetTypeId(petTypeId).stream()
                .map(breedMapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public void deleteById(UUID id) {
        jpaBreedRepository.deleteById(id);
    }
}
