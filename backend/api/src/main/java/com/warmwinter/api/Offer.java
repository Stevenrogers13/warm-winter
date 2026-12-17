package com.warmwinter.api;

public record Offer(
        String id, String donorName, String donorType, String item, String category,
        int quantity, String itemCondition, String area, String expiryDate,
        String description, String status, String claimedBy, String createdAt,
        String claimedAt, String contact) {}