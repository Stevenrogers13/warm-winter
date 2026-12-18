package com.warmwinter.api;

import com.warmwinter.api.ListingModels.ClaimRequest;
import com.warmwinter.api.ListingModels.Listing;
import com.warmwinter.api.ListingModels.ListingRequest;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

@Service
public class ListingService {

    private final DynamoDbClient db;
    private final AlertService alerts;
    private final String table = System.getenv("LISTINGS_TABLE");

    public ListingService(DynamoDbClient db, AlertService alerts) {
        this.db = db;
        this.alerts = alerts;
    }

    public Listing create(ListingRequest r) {
        String bakeryName = required(r.bakeryName(), "bakeryName");
        String item = required(r.item(), "item");
        String area = required(r.area(), "area");
        if (r.quantity() == null || r.quantity() < 1 || r.quantity() > 1000) {
            throw bad("quantity must be between 1 and 1000");
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant collectBy = parse(required(r.collectBy(), "collectBy"), "collectBy");
        if (!collectBy.isAfter(now)) {
            throw bad("collectBy must be in the future");
        }
        Instant preparedAt = r.preparedAt() == null || r.preparedAt().isBlank()
                ? now
                : parse(r.preparedAt(), "preparedAt");

        List<AttributeValue> allergens = r.allergens() == null
                ? List.of()
                : r.allergens().stream()
                        .filter(a -> a != null && !a.isBlank())
                        .map(a -> AttributeValue.fromS(a.trim().toLowerCase()))
                        .toList();

        Map<String, AttributeValue> row = new HashMap<>();
        row.put("id", s(UUID.randomUUID().toString()));
        row.put("bakeryName", s(bakeryName));
        row.put("item", s(item));
        row.put("quantity", AttributeValue.fromN(String.valueOf(r.quantity())));
        row.put("allergens", AttributeValue.fromL(allergens));
        row.put("area", s(area));
        row.put("preparedAt", s(preparedAt.toString()));
        row.put("collectBy", s(collectBy.toString()));
        row.put("status", s("AVAILABLE"));
        row.put("createdAt", s(now.toString()));

        db.putItem(PutItemRequest.builder().tableName(table).item(row).build());
        alerts.publish(area, "Fresh bakery boxes in " + area,
                bakeryName + " listed " + r.quantity() + " x " + item + " in " + area
                        + ". Collect by " + collectBy + ". The first NGO to claim it gets it.");
        return toListing(row);
    }

    public List<Listing> listAvailable(String excludeAllergen) {
        var response = db.scan(ScanRequest.builder()
                .tableName(table)
                .filterExpression("#s = :available AND collectBy > :now")
                .expressionAttributeNames(Map.of("#s", "status"))
                .expressionAttributeValues(Map.of(
                        ":available", s("AVAILABLE"),
                        ":now", s(now())))
                .build());
        String excluded = excludeAllergen == null ? "" : excludeAllergen.trim().toLowerCase();
        return response.items().stream()
                .map(ListingService::toListing)
                .filter(l -> excluded.isEmpty() || !l.allergens().contains(excluded))
                .sorted(Comparator.comparing(Listing::collectBy))
                .toList();
    }

    public Listing get(String id) {
        var response = db.getItem(GetItemRequest.builder()
                .tableName(table)
                .key(Map.of("id", s(id)))
                .consistentRead(true)
                .build());
        if (!response.hasItem()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
        }
        return toListing(response.item());
    }

    public Listing claim(String id, ClaimRequest r) {
        String ngoName = required(r.ngoName(), "ngoName");
        try {
            var response = db.updateItem(UpdateItemRequest.builder()
                    .tableName(table)
                    .key(Map.of("id", s(id)))
                    .updateExpression("SET #s = :claimed, claimedBy = :ngo")
                    .conditionExpression("#s = :available AND collectBy > :now")
                    .expressionAttributeNames(Map.of("#s", "status"))
                    .expressionAttributeValues(Map.of(
                            ":claimed", s("CLAIMED"),
                            ":available", s("AVAILABLE"),
                            ":ngo", s(ngoName),
                            ":now", s(now())))
                    .returnValues(ReturnValue.ALL_NEW)
                    .build());
            return toListing(response.attributes());
        } catch (ConditionalCheckFailedException e) {
            get(id); // throws 404 if the listing does not exist
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Listing is already claimed or has expired");
        }
    }

    private static Listing toListing(Map<String, AttributeValue> i) {
        String collectBy = i.get("collectBy").s();
        String status = i.get("status").s();
        if (status.equals("AVAILABLE") && collectBy.compareTo(now()) <= 0) {
            status = "EXPIRED";
        }
        List<String> allergens = i.containsKey("allergens")
                ? i.get("allergens").l().stream().map(AttributeValue::s).toList()
                : List.of();
        return new Listing(
                i.get("id").s(),
                i.get("bakeryName").s(),
                i.get("item").s(),
                Integer.parseInt(i.get("quantity").n()),
                allergens,
                i.get("area").s(),
                i.get("preparedAt").s(),
                collectBy,
                status,
                i.containsKey("claimedBy") ? i.get("claimedBy").s() : null,
                i.get("createdAt").s());
    }

    private static String now() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
    }

    private static Instant parse(String value, String field) {
        try {
            return Instant.parse(value.trim()).truncatedTo(ChronoUnit.SECONDS);
        } catch (DateTimeParseException e) {
            throw bad(field + " must be an ISO time like 2026-12-17T18:00:00Z");
        }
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
}