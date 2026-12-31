package com.codewalnut.catalog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ProductDto {
    private String id;
    private String name;
    private String category;
    private int priceCents;
}
