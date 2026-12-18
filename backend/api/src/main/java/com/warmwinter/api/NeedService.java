package com.warmwinter.api;

import com.warmwinter.api.Models.Need;
import com.warmwinter.api.Models.NeedRequest;
import com.warmwinter.api.Models.PledgeRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.Update;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

@Service
public class NeedService {

    private static final Set<String> CATEGORIES =
            Set.of("BLANKET", "CLOTHING", "GIFT", "WISH", "FOOD", "OTHER");
    private static final Set<String> MODES = Set.of("PICKUP", "DELIVERY");
    private static final Set<String> DONOR_TYPES = Set.of("INDIVIDUAL", "BUSINESS");
    private static final int INDIVIDUAL_MAX_PER_PLEDGE = 20;

    private final DynamoDbClient db;
    private final AlertService alerts;
    private final EmailService email;
    private final String needsTable = System.getenv("NEEDS_TABLE");
    private final String pledgesTable = System.getenv("PLEDGES_TABLE");

    public NeedService(DynamoDbClient db, AlertService alerts, EmailService email) {
        this.db = db;
        this.alerts = alerts;
        this.email = email;
    }

    public Need create(NeedRequest r) {
        String ngoName = required(r.ngoName(), "ngoName");
        String title = required(r.title(), "title");
        String area = required(r.area(), "area");
        String category = required(r.category(), "category").toUpperCase();
        if (!CATEGORIES.contains(category)) {
            throw bad("category must be one of " + CATEGORIES);
        }
        if (r.quantity() == null || r.quantity() < 1 || r.quantity() > 10000) {
            throw bad("quantity must be between 1 and 10000");
        }

        String neededBy = null;
        if (r.neededBy() != null && !r.neededBy().isBlank()) {
            try {
                neededBy = LocalDate.parse(r.neededBy().trim()).toString();
            } catch (DateTimeParseException e) {
                throw bad("neededBy must be a date like 2026-12-25");
            }
        }
        String interests = clean(r.interests(), 80);
        String topGift = clean(r.topGift(), 40);
        List<AttributeValue> suggestions = r.suggestions() == null
                ? List.of()
                : r.suggestions().stream()
                        .map(x -> clean(x, 40))
                        .filter(x -> x != null)
                        .limit(4)
                        .map(AttributeValue::fromS)
                        .toList();

        Map<String, AttributeValue> item = new HashMap<>();
        item.put("id", s(UUID.randomUUID().toString()));
        item.put("ngoName", s(ngoName));
        item.put("title", s(title));
        item.put("description", s(r.description() == null ? "" : r.description().trim()));
        item.put("category", s(category));
        item.put("area", s(area));
        item.put("qtyNeeded", n(r.quantity()));
        item.put("qtyRemaining", n(r.quantity()));
        item.put("createdAt", s(Instant.now().toString()));
        item.put("suggestions", AttributeValue.fromL(suggestions));
        if (neededBy != null) {
            item.put("neededBy", s(neededBy));
        }
        if (interests != null) {
            item.put("interests", s(interests));
        }
        if (topGift != null) {
            item.put("topGift", s(topGift));
        }

        db.putItem(PutItemRequest.builder().tableName(needsTable).item(item).build());
        if (category.equals("WISH")) {
            alerts.publish(area, "New winter wish in " + area,
                    "A child's wish (" + title.replace("Wish for ", "") + ") was posted by " + ngoName + " in " + area
                            + ". The wish is anonymous. Be their Secret Santa.");
        } else {
            alerts.publish(area, "New need in " + area,
                    ngoName + " needs " + r.quantity() + " x " + title + " in " + area
                            + (neededBy != null ? ". Needed by " + neededBy + "." : "."));
        }
        return toNeed(item);
    }

    public List<Need> listOpen() {
        var response = db.scan(ScanRequest.builder()
                .tableName(needsTable)
                .filterExpression("qtyRemaining > :zero")
                .expressionAttributeValues(Map.of(":zero", n(0)))
                .build());
        return response.items().stream()
                .map(NeedService::toNeed)
                .sorted(Comparator.comparing(Need::createdAt).reversed())
                .toList();
    }

    public Need get(String id) {
        var response = db.getItem(GetItemRequest.builder()
                .tableName(needsTable)
                .key(Map.of("id", s(id)))
                .consistentRead(true)
                .build());
        if (!response.hasItem()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Need not found");
        }
        return toNeed(response.item());
    }

    public Models.PledgeResult pledge(String needId, PledgeRequest r) {
        String donorName = required(r.donorName(), "donorName");
        String donorType = required(r.donorType(), "donorType").toUpperCase();
        String mode = required(r.mode(), "mode").toUpperCase();
        if (!DONOR_TYPES.contains(donorType)) {
            throw bad("donorType must be one of " + DONOR_TYPES);
        }
        if (!MODES.contains(mode)) {
            throw bad("mode must be one of " + MODES);
        }
        if (r.quantity() == null || r.quantity() < 1) {
            throw bad("quantity must be at least 1");
        }
        int quantity = r.quantity();
        if (donorType.equals("INDIVIDUAL") && quantity > INDIVIDUAL_MAX_PER_PLEDGE) {
            throw bad("individuals can pledge at most " + INDIVIDUAL_MAX_PER_PLEDGE + " items at once");
        }
        String gift = clean(r.gift(), 60);
        String donorEmail = EmailService.validOrNull(r.email());
        if (r.email() != null && !r.email().isBlank() && donorEmail == null) {
            throw bad("Please enter a valid email address or leave it empty");
        }

        Update decrement = Update.builder()
                .tableName(needsTable)
                .key(Map.of("id", s(needId)))
                .updateExpression("SET qtyRemaining = qtyRemaining - :q")
                .conditionExpression("attribute_exists(id) AND qtyRemaining >= :q")
                .expressionAttributeValues(Map.of(":q", n(quantity)))
                .build();

        Map<String, AttributeValue> pledge = new HashMap<>();
        pledge.put("needId", s(needId));
        pledge.put("pledgeId", s(UUID.randomUUID().toString()));
        pledge.put("donorName", s(donorName));
        pledge.put("donorType", s(donorType));
        pledge.put("mode", s(mode));
        pledge.put("quantity", n(quantity));
        pledge.put("createdAt", s(Instant.now().toString()));
        if (gift != null) {
            pledge.put("gift", s(gift));
        }
        if (donorEmail != null) {
            pledge.put("donorEmail", s(donorEmail));
        }

        try {
            db.transactWriteItems(TransactWriteItemsRequest.builder()
                    .transactItems(
                            TransactWriteItem.builder().update(decrement).build(),
                            TransactWriteItem.builder()
                                    .put(Put.builder().tableName(pledgesTable).item(pledge).build())
                                    .build())
                    .build());
        } catch (TransactionCanceledException e) {
            get(needId); // throws 404 if the need does not exist
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Not enough items remaining for this pledge");
        }
        Need updated = get(needId);
        if (donorEmail != null) {
            email.sendPledgeConfirmation(donorEmail, donorName, updated.ngoName(), updated.title(),
                    quantity, mode, pledge.get("pledgeId").s());
        }
        return new Models.PledgeResult(updated, EmailService.ref(pledge.get("pledgeId").s()));
    }

    /** Pledges that an NGO has not yet marked as received, newest first. */
    public List<Models.PendingPledge> pendingPledges() {
        var response = db.scan(ScanRequest.builder()
                .tableName(pledgesTable)
                .filterExpression("attribute_not_exists(receivedAt)")
                .build());
        Map<String, Need> needs = new HashMap<>();
        return response.items().stream()
                .map(i -> {
                    String needId = i.get("needId").s();
                    Need need = needs.computeIfAbsent(needId, id -> {
                        try {
                            return get(id);
                        } catch (ResponseStatusException e) {
                            return null;
                        }
                    });
                    if (need == null) {
                        return null;
                    }
                    return new Models.PendingPledge(needId, i.get("pledgeId").s(), need.ngoName(),
                            need.title(), i.get("donorName").s(),
                            Integer.parseInt(i.get("quantity").n()), i.get("mode").s(),
                            i.containsKey("gift") ? i.get("gift").s() : null,
                            i.get("createdAt").s(), i.containsKey("donorEmail"));
                })
                .filter(x -> x != null)
                .sorted(Comparator.comparing(Models.PendingPledge::createdAt).reversed())
                .limit(50)
                .toList();
    }

    /** Marks a pledge as received and emails the donor a receipt when they left an address. */
    public Map<String, Object> markReceived(String needId, String pledgeId) {
        var existing = db.getItem(GetItemRequest.builder()
                .tableName(pledgesTable)
                .key(Map.of("needId", s(needId), "pledgeId", s(pledgeId)))
                .consistentRead(true)
                .build());
        if (!existing.hasItem()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Pledge not found");
        }
        try {
            db.updateItem(UpdateItemRequest.builder()
                    .tableName(pledgesTable)
                    .key(Map.of("needId", s(needId), "pledgeId", s(pledgeId)))
                    .updateExpression("SET receivedAt = :t")
                    .conditionExpression("attribute_not_exists(receivedAt)")
                    .expressionAttributeValues(Map.of(":t", s(Instant.now().toString())))
                    .build());
        } catch (ConditionalCheckFailedException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already marked as received");
        }
        var i = existing.item();
        boolean emailed = false;
        if (i.containsKey("donorEmail")) {
            Need need = get(needId);
            emailed = email.sendReceipt(i.get("donorEmail").s(), i.get("donorName").s(), need.ngoName(),
                    need.title(), Integer.parseInt(i.get("quantity").n()), pledgeId);
        }
        return Map.of("received", true, "emailed", emailed);
    }

    private static Need toNeed(Map<String, AttributeValue> i) {
        int remaining = Integer.parseInt(i.get("qtyRemaining").n());
        List<String> suggestions = i.containsKey("suggestions")
                ? i.get("suggestions").l().stream().map(AttributeValue::s).toList()
                : List.of();
        return new Need(
                i.get("id").s(),
                i.get("ngoName").s(),
                i.get("title").s(),
                i.containsKey("description") ? i.get("description").s() : "",
                i.get("category").s(),
                i.get("area").s(),
                Integer.parseInt(i.get("qtyNeeded").n()),
                remaining,
                remaining == 0 ? "FULFILLED" : "OPEN",
                i.get("createdAt").s(),
                i.containsKey("neededBy") ? i.get("neededBy").s() : null,
                i.containsKey("interests") ? i.get("interests").s() : null,
                suggestions,
                i.containsKey("topGift") ? i.get("topGift").s() : null);
    }

    private static String clean(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw bad(field + " is required");
        }
        return value.trim();
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static AttributeValue s(String value) {
        return AttributeValue.fromS(value);
    }

    private static AttributeValue n(int value) {
        return AttributeValue.fromN(String.valueOf(value));
    }
}