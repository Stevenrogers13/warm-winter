package com.warmwinter.api;

import com.warmwinter.api.ListingModels.ClaimRequest;
import com.warmwinter.api.ListingModels.Listing;
import com.warmwinter.api.ListingModels.ListingRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/listings")
public class ListingController {

    private final ListingService service;

    public ListingController(ListingService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Listing create(@RequestBody ListingRequest request) {
        return service.create(request);
    }

    @GetMapping
    public List<Listing> listAvailable(@RequestParam(required = false) String excludeAllergen) {
        return service.listAvailable(excludeAllergen);
    }

    @GetMapping("/{id}")
    public Listing get(@PathVariable String id) {
        return service.get(id);
    }

    @PostMapping("/{id}/claim")
    public Listing claim(@PathVariable String id, @RequestBody ClaimRequest request) {
        return service.claim(id, request);
    }
}