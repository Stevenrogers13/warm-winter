package com.warmwinter.api;

import java.util.List;

public final class ListingModels {

    private ListingModels() {
    }

    public record Listing(String id, String bakeryName, String item, int quantity,
                          List<String> allergens, String area, String preparedAt,
                          String collectBy, String status, String claimedBy, String createdAt) {
    }

    public record ListingRequest(String bakeryName, String item, Integer quantity,
                                 List<String> allergens, String area,
                                 String preparedAt, String collectBy) {
    }

    public record ClaimRequest(String ngoName) {
    }
}