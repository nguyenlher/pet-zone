package com.petstore.statisticsservice.domain.model;

import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TopProduct {
    private UUID id;
    private String name;
    private String imageUrl;
    private Double price;
    private Long quantitySold;
    private Double totalRevenue;
    private Integer rank;
    private String category;
}
