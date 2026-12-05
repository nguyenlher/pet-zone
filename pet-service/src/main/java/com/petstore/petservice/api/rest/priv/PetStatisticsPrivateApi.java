package com.petstore.petservice.api.rest.priv;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.petservice.api.dto.PetStatisticsDto;
import com.petstore.petservice.domain.repository.PetStatisticsRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Private Pet Statistics Controller for inter-service communication
 * Used by statistics-service to get pet statistics data (CQRS Hướng 1)
 */
@RestController
@RequestMapping("/private/pets/statistics")
@RequiredArgsConstructor
@Slf4j
public class PetStatisticsPrivateApi {

    private final PetStatisticsRepository petStatisticsRepository;

    @GetMapping
    public ResponseEntity<PetStatisticsDto> getPetStatistics(
            @RequestParam(required = false, defaultValue = "10") Integer topPetsLimit
    ) {
        log.info("Private API: Getting pet statistics");

        int limit = topPetsLimit != null ? topPetsLimit : 10;

        Long totalPets = petStatisticsRepository.countTotalPets();
        Long availablePets = petStatisticsRepository.countPetsByStatus("AVAILABLE");
        Long soldPets = petStatisticsRepository.countPetsByStatus("SOLD");
        Long reservedPets = petStatisticsRepository.countPetsByStatus("RESERVED");

        List<PetStatisticsDto.TopPetDto> topViewedPets = petStatisticsRepository
                .getTopViewedPets(limit)
                .stream()
                .map(data -> PetStatisticsDto.TopPetDto.builder()
                        .id(data.id())
                        .name(data.name())
                        .imageUrl(data.imageUrl())
                        .price(data.price())
                        .viewCount(data.viewCount())
                        .build())
                .toList();

        PetStatisticsDto dto = PetStatisticsDto.builder()
                .totalPets(totalPets)
                .availablePets(availablePets)
                .soldPets(soldPets)
                .reservedPets(reservedPets)
                .topViewedPets(topViewedPets)
                .build();

        return ResponseEntity.ok(dto);
    }
}
