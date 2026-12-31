package com.codewalnut.catalog.controller;

import com.codewalnut.catalog.service.CatalogService;
import com.codewalnut.catalog.service.SearchResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@RestController
@RequestMapping("/api/products")
public class CatalogController {

    private final CatalogService service;

    public CatalogController(CatalogService service) { this.service = service; }

    @GetMapping("/search")
    public SearchResponse search(
            HttpServletRequest httpRequest,
            @RequestParam(defaultValue = "") String category,
            @RequestParam(defaultValue = "0") String page,
            @RequestParam(defaultValue = "20") String size) {

        // Read q from raw query string to preserve '+' as literal (not space)
        String rawQuery = httpRequest.getQueryString();
        String q = "";
        if (rawQuery != null) {
            for (String part : rawQuery.split("&")) {
                if (part.startsWith("q=")) {
                    // Decode percent-encoding but NOT '+' → space (use %20 for space)
                    try {
                        q = java.net.URLDecoder.decode(
                                part.substring(2).replace("+", "%2B"),
                                java.nio.charset.StandardCharsets.UTF_8);
                    } catch (IllegalArgumentException e) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed query parameter");
                    }
                    break;
                }
            }
        }

        int pageInt;
        int sizeInt;
        try { pageInt = Integer.parseInt(page); }
        catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page parameter");
        }
        try { sizeInt = Integer.parseInt(size); }
        catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid size parameter");
        }

        log.info("Search request — q='{}', category='{}', page={}, size={}", 
                 q.length() > 80 ? q.substring(0, 80) + "…" : q, category, pageInt, sizeInt);
        SearchResponse response = service.search(q, category, pageInt, sizeInt);
        log.info("Search returned {} of {} total results", response.items().size(), response.total());
        return response;
    }

    public record VisibilityRequest(Boolean active) {}

    @PatchMapping("/{id}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void visibility(@PathVariable String id, @RequestBody VisibilityRequest body) {
        if (body.active() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "active is required");
        log.info("Visibility update — product '{}' set to active={}", id, body.active());
        service.setVisibility(id, body.active());
    }
}
