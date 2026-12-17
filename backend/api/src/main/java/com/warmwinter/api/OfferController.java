package com.warmwinter.api;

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
@RequestMapping("/offers")
public class OfferController {

    private final OfferService service;

    public OfferController(OfferService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Offer create(@RequestBody OfferRequest request) {
        return service.create(request);
    }

    @GetMapping
    public List<Offer> list(@RequestParam(name = "area", required = false) String area,
                            @RequestParam(name = "category", required = false) String category) {
        return service.listAvailable(area, category);
    }

    @GetMapping("/{id}")
    public Offer get(@PathVariable("id") String id) {
        return service.get(id);
    }

    @PostMapping("/{id}/claim")
    public Offer claim(@PathVariable("id") String id, @RequestBody OfferClaimRequest request) {
        return service.claim(id, request);
    }
}