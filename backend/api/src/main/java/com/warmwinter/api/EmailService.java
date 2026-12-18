package com.warmwinter.api;

import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

/** Pledge confirmations and receipts through Amazon SES. A failed send never breaks a request. */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]{1,100}\\.[^@\\s]{2,}$");
    private static final String SITE = "https://main.d3f7l6f4g2tn3u.amplifyapp.com";

    private final SesV2Client ses;
    private final String sender = System.getenv("SENDER_EMAIL");

    public EmailService(SesV2Client ses) {
        this.ses = ses;
    }

    /** Returns the trimmed address when it looks valid, otherwise null. */
    public static String validOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= 120 && EMAIL.matcher(trimmed).matches() ? trimmed : null;
    }

    public boolean sendPledgeConfirmation(String to, String donor, String ngo, String item,
                                          int quantity, String mode, String pledgeId) {
        String how = mode.equals("DELIVERY") ? "You will deliver it to the NGO." : "The NGO will arrange pickup.";
        String body = "Hello " + donor + ",\n\n"
                + "Thank you for your pledge on Warm Winter.\n\n"
                + "  NGO: " + ngo + "\n"
                + "  Item: " + quantity + " x " + item + "\n"
                + "  " + how + "\n"
                + "  Reference: " + ref(pledgeId) + "\n\n"
                + "When the NGO receives your items, you will get a receipt by email.\n\n"
                + "Warm Winter " + SITE + "\n"
                + "No money is handled on this site.";
        return send(to, "Your Warm Winter pledge " + ref(pledgeId), body);
    }

    public boolean sendReceipt(String to, String donor, String ngo, String item, int quantity, String pledgeId) {
        String body = "Hello " + donor + ",\n\n"
                + ngo + " has marked your pledge as received. Thank you!\n\n"
                + "  RECEIPT " + ref(pledgeId) + "\n"
                + "  Received by: " + ngo + "\n"
                + "  Items: " + quantity + " x " + item + "\n\n"
                + "This is a thank-you slip, not a tax document.\n\n"
                + "Warm Winter " + SITE;
        return send(to, "Receipt " + ref(pledgeId) + ": " + ngo + " received your pledge", body);
    }

    private boolean send(String to, String subject, String text) {
        if (sender == null || sender.isBlank()) {
            log.warn("SENDER_EMAIL is not set, email skipped");
            return false;
        }
        try {
            ses.sendEmail(SendEmailRequest.builder()
                    .fromEmailAddress(sender)
                    .destination(Destination.builder().toAddresses(to).build())
                    .content(EmailContent.builder().simple(Message.builder()
                            .subject(Content.builder().data(clean(subject)).charset("UTF-8").build())
                            .body(Body.builder().text(Content.builder().data(text).charset("UTF-8").build()).build())
                            .build()).build())
                    .build());
            return true;
        } catch (RuntimeException e) {
            log.warn("Email not sent: {}", e.toString());
            return false;
        }
    }

    public static String ref(String pledgeId) {
        return "WW-" + pledgeId.substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static String clean(String text) {
        String t = text.replaceAll("[\\r\\n]", " ").trim();
        return t.length() > 150 ? t.substring(0, 150) : t;
    }
}
