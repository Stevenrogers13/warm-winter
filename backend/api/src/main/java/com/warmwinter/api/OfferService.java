package com.warmwinter.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
public class OfferService {

    private static final Set<String> CATEGORIES = Set.of("FOOD", "TOYS", "CLOTHES", "BLANKETS", "OTHER");
    private static final Set<String> DONOR_TYPES = Set.of("INDIVIDUAL", "BAKERY", "BUSINESS", "NGO");
    private static final Set<String> CONDITIONS = Set.of("NEW", "GENTLY_USED", "SEALED_PACKED");
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final DynamoDbClient db;
    private final AlertService alerts;
    private final String table = System.getenv("OFFERS_TABLE");

    public OfferService(DynamoDbClient db, AlertService alerts) {
        this.db = db;
        this.alerts = alerts;
    }

    public Offer create(OfferRequest r) {
        String donorName = require(r.donorName(), "donorName", 60);
        String item = require(r.item(), "item", 80);
        String area = require(r.area(), "area", 60);
        String donorType = require(r.donorType(), "donorType", 20).toUpperCase();
        String category = require(r.category(), "category", 20).toUpperCase();
        if (!DONOR_TYPES.contains(donorType)) throw bad("Unknown donor type");
        if (!CATEGORIES.contains(category)) throw bad("Unknown category");
        if (r.quantity() == null || r.quantity() < 1 || r.quantity() > 1000) throw bad("Quantity must be 1 to 1000");

        String condition = clean(r.itemCondition(), 20);
        if (condition != null) {
            condition = condition.toUpperCase();
            if (!CONDITIONS.contains(condition)) throw bad("Unknown condition");
        }

        String expiry = clean(r.expiryDate(), 10);
        if (expiry != null) {
            try {
                if (LocalDate.parse(expiry).isBefore(LocalDate.now(INDIA))) throw bad("Expiry date has passed");
            } catch (DateTimeParseException e) {
                throw bad("Expiry date must look like 2027-03-01");
            }
        }
        if (category.equals("FOOD")) {
            if (!Boolean.TRUE.equals(r.sealedConfirmed())) throw bad("Only sealed, packaged food can be offered");
            if (expiry == null) throw bad("Food needs an expiry date");
        }

        String id = UUID.randomUUID().toString();
        String now = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();

        Map<String, AttributeValue> map = new java.util.HashMap<>();
        map.put("id", str(id));
        map.put("donorName", str(donorName));
        map.put("donorType", str(donorType));
        map.put("item", str(item));
        map.put("category", str(category));
        map.put("quantity", AttributeValue.builder().n(String.valueOf(r.quantity())).build());
        map.put("area", str(area));
        map.put("status", str("AVAILABLE"));
        map.put("createdAt", str(now));
        putIfPresent(map, "itemCondition", condition);
        putIfPresent(map, "expiryDate", expiry);
        putIfPresent(map, "description", clean(r.description(), 200));
        putIfPresent(map, "contact", clean(r.contact(), 80));

        db.putItem(PutItemRequest.builder().tableName(table).item(map).build());
        alerts.publish(area, "Free offer in " + area,
                r.quantity() + " x " + item + " offered free in " + area + ". NGOs can claim it on Warm Winter.");
        return toOffer(map, false);
    }

    public List<Offer> listAvailable(String area, String category) {
        String today = LocalDate.now(INDIA).toString();
        ScanRequest scan = ScanRequest.builder()
                .tableName(table)
                .filterExpression("#s = :a AND (attribute_not_exists(expiryDate) OR expiryDate >= :today)")
                .expressionAttributeNames(Map.of("#s", "status"))
                .expressionAttributeValues(Map.of(":a", str("AVAILABLE"), ":today", str(today)))
                .build();

        List<Offer> out = new ArrayList<>();
        for (Map<String, AttributeValue> m : db.scan(scan).items()) {
            Offer o = toOffer(m, false);
            if (area != null && !area.isBlank() && !o.area().equalsIgnoreCase(area.trim())) continue;
            if (category != null && !category.isBlank() && !o.category().equalsIgnoreCase(category.trim())) continue;
            out.add(o);
        }
        out.sort(Comparator.comparing(Offer::createdAt).reversed());
        return out;
    }

    public Offer get(String id) {
        Map<String, AttributeValue> m = db.getItem(
                GetItemRequest.builder().tableName(table).key(Map.of("id", str(id))).build()).item();
        if (m == null || m.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return toOffer(m, false);
    }

    public Offer claim(String id, OfferClaimRequest r) {
        String ngo = require(r.ngoName(), "ngoName", 60);
        String now = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        String today = LocalDate.now(INDIA).toString();
        try {
            Map<String, AttributeValue> updated = db.updateItem(UpdateItemRequest.builder()
                    .tableName(table)
                    .key(Map.of("id", str(id)))
                    .updateExpression("SET #s = :claimed, claimedBy = :by, claimedAt = :at")
                    .conditionExpression("#s = :available AND (attribute_not_exists(expiryDate) OR expiryDate >= :today)")
                    .expressionAttributeNames(Map.of("#s", "status"))
                    .expressionAttributeValues(Map.of(
                            ":claimed", str("CLAIMED"),
                            ":available", str("AVAILABLE"),
                            ":by", str(ngo),
                            ":at", str(now),
                            ":today", str(today)))
                    .returnValues(ReturnValue.ALL_NEW)
                    .build()).attributes();
            return toOffer(updated, true);
        } catch (ConditionalCheckFailedException e) {
            get(id);
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
    }

    private Offer toOffer(Map<String, AttributeValue> m, boolean revealContact) {
        String status = s(m, "status");
        String expiry = s(m, "expiryDate");
        if ("AVAILABLE".equals(status) && expiry != null && expiry.compareTo(LocalDate.now(INDIA).toString()) < 0) {
            status = "EXPIRED";
        }
        return new Offer(
                s(m, "id"), s(m, "donorName"), s(m, "donorType"), s(m, "item"), s(m, "category"),
                Integer.parseInt(m.get("quantity").n()), s(m, "itemCondition"), s(m, "area"), expiry,
                s(m, "description"), status, s(m, "claimedBy"), s(m, "createdAt"), s(m, "claimedAt"),
                revealContact ? s(m, "contact") : null);
    }

    private static String s(Map<String, AttributeValue> m, String key) {
        AttributeValue v = m.get(key);
        return v == null ? null : v.s();
    }

    private static AttributeValue str(String v) {
        return AttributeValue.builder().s(v).build();
    }

    private static void putIfPresent(Map<String, AttributeValue> m, String key, String v) {
        if (v != null) m.put(key, str(v));
    }

    private static String clean(String v, int max) {
        if (v == null) return null;
        String t = v.trim();
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static String require(String v, String field, int max) {
        String t = clean(v, max);
        if (t == null) throw bad(field + " is required");
        return t;
    }

    private static ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}