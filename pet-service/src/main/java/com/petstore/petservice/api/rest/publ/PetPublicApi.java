package com.petstore.petservice.api.rest.publ;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.petservice.api.dto.request.Pet3DModelSaveRequest;
import com.petstore.petservice.api.dto.response.Pet3DModelResponse;
import com.petstore.petservice.api.dto.response.PetDetailResponse;
import com.petstore.petservice.api.dto.response.PetResponse;
import com.petstore.petservice.domain.model.Pet;
import com.petstore.petservice.domain.model.Pet3DModel;
import com.petstore.petservice.domain.model.enums.PetStatus;
import com.petstore.petservice.domain.service.PetService;
import com.petstore.petservice.infra.mapper.Pet3DModelMapper;
import com.petstore.petservice.infra.mapper.PetMapper;
import com.petstore.petservice.utils.PetApiPath;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(PetApiPath.PET_PUBLIC_BASE)
@RequiredArgsConstructor
public class PetPublicApi {

    private final PetService petService;
    private final PetMapper petMapper;
    private final Pet3DModelMapper pet3DModelMapper;

    @GetMapping("/filter")
    public ResponseEntity<Page<PetResponse>> getPetsWithFilters(
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) PetStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDirection) {
        
        Sort sort = sortDirection.equalsIgnoreCase("ASC") 
                ? Sort.by(sortBy).ascending() 
                : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<Pet> pets = petService.getPetsWithFilters(minPrice, maxPrice, status, keyword, pageable);
        return ResponseEntity.ok(pets.map(petMapper::toResponse));
    }

    @GetMapping(PetApiPath.PET_PUBLIC_BY_ID)
    public ResponseEntity<PetDetailResponse> getPetById(@PathVariable UUID petId) {
        Pet pet = petService.getById(petId);
        return ResponseEntity.ok(petMapper.toDetailResponse(pet));
    }

    @GetMapping(PetApiPath.PET_PUBLIC_BY_STATUS)
    public ResponseEntity<Page<PetResponse>> getPetsByStatus(
            @PathVariable PetStatus status,
            @PageableDefault(size = 12, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<Pet> pets = petService.getByStatus(status, pageable);
        return ResponseEntity.ok(pets.map(petMapper::toResponse));
    }

    @GetMapping
    public ResponseEntity<Page<PetResponse>> getAllPets(
            @PageableDefault(size = 12, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<Pet> pets = petService.getAll(pageable);
        return ResponseEntity.ok(pets.map(petMapper::toResponse));
    }

    @GetMapping(PetApiPath.PET_PUBLIC_INCREMENT_VIEW)
    public ResponseEntity<Void> incrementViewCount(@PathVariable UUID petId) {
        petService.incrementViewCount(petId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/3d-model")
    public ResponseEntity<Pet3DModelResponse> save3DModel(@Valid @RequestBody Pet3DModelSaveRequest request) {
        Pet3DModel model = pet3DModelMapper.toDomain(request);
        Pet3DModel saved = petService.save3DModel(model);
        return ResponseEntity.ok(pet3DModelMapper.toResponse(saved));
    }
}
