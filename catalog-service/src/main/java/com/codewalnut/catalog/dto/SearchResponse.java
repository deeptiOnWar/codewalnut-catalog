package com.codewalnut.catalog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class SearchResponse {
    private List<ProductDto> items;
    private int page;
    private int size;
    private long total;
    private int totalPages;
}
