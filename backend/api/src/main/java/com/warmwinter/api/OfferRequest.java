package com.warmwinter.api;

public record OfferRequest(
        String donorName, String donorType, String item, String category,
        Integer quantity, String itemCondition, String area, String expiryDate,
        String description, String contact, Boolean sealedConfirmed) {}