package com.warmwinter.api;

import com.warmwinter.api.StoryModels.FulfilledNeed;
import com.warmwinter.api.StoryModels.Story;
import com.warmwinter.api.StoryModels.StoryRequest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;

/** Thank-you stories. One story per fulfilled need; the story id is the need id. */
@Service
public class StoryService {

    private static final int MIN_LENGTH = 20;
    private static final int MAX_LENGTH = 400;
    private static final Set<String> ICONS =
            Set.of("BLANKET", "FOOD", "TOY", "COAT", "BOOK", "HEART");

    private final DynamoDbClient db;
    private final String storiesTable = System.getenv("STORIES_TABLE");
    private final String needsTable = System.getenv("NEEDS_TABLE");

    public StoryService(DynamoDbClient db) {
        this.db = db;
    }

    public List<Story> list() {
        return db.scan(ScanRequest.builder().tableName(storiesTable).build()).items().stream()
                .map(StoryService::toStory)
                .sorted(Comparator.comparing(Story::createdAt).reversed())
                .limit(30)
                .toList();
    }

    /** Fulfilled needs that do not have a story yet. */
    public List<FulfilledNeed> fulfilledWithoutStory() {
        Set<String> told = db.scan(ScanRequest.builder().tableName(storiesTable).build()).items().stream()
                .map(i -> i.get("id").s())
                .collect(Collectors.toSet());
        return db.scan(ScanRequest.builder()
                        .tableName(needsTable)
                        .filterExpression("qtyRemaining = :zero")
                        .expressionAttributeValues(Map.of(":zero", AttributeValue.fromN("0")))
                        .build())
                .items().stream()
                .filter(i -> !told.contains(i.get("id").s()))
                .filter(i -> !"WISH".equals(text(i, "category")))
                .map(i -> new FulfilledNeed(i.get("id").s(), text(i, "ngoName"), text(i, "title"), text(i, "area")))
                .toList();
    }

    public Story create(StoryRequest r) {
        String needId = r.needId() == null ? "" : r.needId().trim();
        String text = r.story() == null ? "" : r.story().trim().replaceAll("\\s+", " ");
        String icon = r.icon() == null || r.icon().isBlank() ? "HEART" : r.icon().trim().toUpperCase();
        if (!ICONS.contains(icon)) {
            throw bad("Unknown picture");
        }
        if (needId.isEmpty()) {
            throw bad("Choose the fulfilled need this story is about");
        }
        if (text.length() < MIN_LENGTH || text.length() > MAX_LENGTH) {
            throw bad("The story must be " + MIN_LENGTH + " to " + MAX_LENGTH + " characters");
        }
        var found = db.getItem(GetItemRequest.builder()
                .tableName(needsTable)
                .key(Map.of("id", AttributeValue.fromS(needId)))
                .consistentRead(true)
                .build());
        if (!found.hasItem()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Need not found");
        }
        Map<String, AttributeValue> need = found.item();
        AttributeValue left = need.get("qtyRemaining");
        boolean fulfilled = left != null && left.n() != null && Integer.parseInt(left.n()) == 0;
        if (!fulfilled || "WISH".equals(text(need, "category"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only fulfilled needs can have a story");
        }
        Map<String, AttributeValue> row = new HashMap<>();
        row.put("id", AttributeValue.fromS(needId));
        row.put("ngoName", AttributeValue.fromS(text(need, "ngoName")));
        row.put("title", AttributeValue.fromS(text(need, "title")));
        row.put("area", AttributeValue.fromS(text(need, "area")));
        row.put("story", AttributeValue.fromS(text));
        row.put("icon", AttributeValue.fromS(icon));
        row.put("createdAt", AttributeValue.fromS(Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()));
        try {
            db.putItem(PutItemRequest.builder()
                    .tableName(storiesTable)
                    .item(row)
                    .conditionExpression("attribute_not_exists(id)")
                    .build());
        } catch (ConditionalCheckFailedException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This need already has a story");
        }
        return toStory(row);
    }

    private static Story toStory(Map<String, AttributeValue> i) {
        return new Story(text(i, "id"), text(i, "ngoName"), text(i, "title"), text(i, "area"),
                text(i, "story"), text(i, "icon").isEmpty() ? "HEART" : text(i, "icon"), text(i, "createdAt"));
    }

    private static String text(Map<String, AttributeValue> i, String key) {
        AttributeValue v = i.get(key);
        return v == null || v.s() == null ? "" : v.s();
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
