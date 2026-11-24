package com.petstore.statisticsservice.domain.client;

import java.util.List;

public interface PetClient {

    record TopPetDTO(
            String id,
            String name,
            String imageUrl,
            Double price,
            Integer viewCount
    ) {}

    record PetStatisticDTO(
            Long totalPets,
            Long availablePets,
            Long soldPets,
            Long reservedPets,
            List<TopPetDTO> topViewedPets
    ) {}

    PetStatisticDTO getPetStatistics(Integer topPetsLimit);
}
