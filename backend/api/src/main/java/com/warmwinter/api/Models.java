package com.warmwinter.api;

public final class Models {

    private Models() {
    }

    public record Need(String id, String ngoName, String title, String description,
                       String category, String area, int qtyNeeded, int qtyRemaining,
                       String status, String createdAt) {
    }

    public record NeedRequest(String ngoName, String title, String description,
                              String category, String area, Integer quantity) {
    }

    public record PledgeRequest(String donorName, String donorType, Integer quantity, String mode) {
    }
}