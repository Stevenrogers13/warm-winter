package com.warmwinter.api;

public final class StoryModels {

    private StoryModels() {
    }

    public record Story(String id, String ngoName, String title, String area,
                        String story, String icon, String createdAt) {
    }

    public record StoryRequest(String needId, String story, String icon) {
    }

    public record FulfilledNeed(String id, String ngoName, String title, String area) {
    }
}
