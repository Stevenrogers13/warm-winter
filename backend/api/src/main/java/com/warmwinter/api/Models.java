package com.warmwinter.api;

import java.util.List;

public final class Models {

    private Models() {
    }

    public record Need(String id, String ngoName, String title, String description,
                       String category, String area, int qtyNeeded, int qtyRemaining,
                       String status, String createdAt, String neededBy, String interests,
                       List<String> suggestions, String topGift) {
    }

    public record NeedRequest(String ngoName, String title, String description,
                              String category, String area, Integer quantity,
                              String neededBy, String interests,
                              List<String> suggestions, String topGift) {
    }

    public record PendingPledge(String needId, String pledgeId, String ngoName, String title,
                                String donorName, int quantity, String mode, String gift,
                                String createdAt, boolean hasEmail) {
    }

    public record PledgeResult(Need need, String ref) {
    }

    public record PledgeRequest(String donorName, String donorType, Integer quantity,
                                String mode, String gift, String email) {
    }
}