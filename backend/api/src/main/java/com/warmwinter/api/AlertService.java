package com.warmwinter.api;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sns.model.SnsException;
import software.amazon.awssdk.services.sns.model.SubscribeRequest;

/** Email alerts by area, built on one Amazon SNS topic with a per-subscriber filter policy. */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]{1,100}\\.[^@\\s]{2,}$");
    private static final Pattern AREA = Pattern.compile("^[\\p{L}\\p{N} .,'-]{1,60}$");
    private static final String SITE = "https://main.d3f7l6f4g2tn3u.amplifyapp.com";

    private final SnsClient sns;
    private final String topicArn = System.getenv("ALERTS_TOPIC");

    public AlertService(SnsClient sns) {
        this.sns = sns;
    }

    /** Subscribes an email address. SNS sends a confirmation email first. An empty area means every area. */
    public String subscribe(AlertRequest r) {
        String email = r.email() == null ? "" : r.email().trim();
        if (email.length() > 120 || !EMAIL.matcher(email).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please enter a valid email address");
        }
        String area = normalise(r.area());
        if (!area.isEmpty() && !AREA.matcher(area).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Area has unsupported characters");
        }
        if (topicArn == null || topicArn.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Alerts are not set up");
        }
        Map<String, String> attributes = new HashMap<>();
        if (!area.isEmpty()) {
            attributes.put("FilterPolicy", "{\"area\":[\"" + area + "\"]}");
        }
        try {
            sns.subscribe(SubscribeRequest.builder()
                    .topicArn(topicArn)
                    .protocol("email")
                    .endpoint(email)
                    .attributes(attributes)
                    .returnSubscriptionArn(false)
                    .build());
            return "CHECK_EMAIL";
        } catch (SnsException e) {
            String message = e.getMessage() == null ? "" : e.getMessage();
            if (message.contains("already exists")) {
                return "ALREADY_SUBSCRIBED";
            }
            log.warn("Subscribe failed: {}", message);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not subscribe that email");
        }
    }

    /** Sends an alert for an area. Never fails the request that triggered it. */
    public void publish(String area, String subject, String body) {
        if (topicArn == null || topicArn.isBlank()) {
            return;
        }
        try {
            sns.publish(PublishRequest.builder()
                    .topicArn(topicArn)
                    .subject(cutAscii(subject, 90))
                    .message(body + "\n\nOpen Warm Winter: " + SITE)
                    .messageAttributes(Map.of("area", MessageAttributeValue.builder()
                            .dataType("String")
                            .stringValue(normalise(area))
                            .build()))
                    .build());
        } catch (RuntimeException e) {
            log.warn("Alert not sent: {}", e.toString());
        }
    }

    private static String normalise(String area) {
        return area == null ? "" : area.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    private static String cutAscii(String text, int max) {
        String clean = text.replaceAll("[^\\x20-\\x7E]", "").trim();
        return clean.length() > max ? clean.substring(0, max) : clean;
    }
}
