package com.powerbank.shared.email;

import com.powerbank.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.shared.Errors;

/** Sends transactional mail through Mailjet's REST API. Secrets come only from environment config. */
@Service
public class EmailDeliveryService {
    private final RestClient client = RestClient.create();
    private final String apiKey;
    private final String secretKey;
    private final String from;
    private final String senderName;
    private final boolean enabled;

    public EmailDeliveryService(@Value("${app.mail.api-key:}") String apiKey,
                                @Value("${app.mail.secret-key:}") String secretKey,
                                @Value("${app.mail.from:}") String from,
                                @Value("${app.mail.sender-name:PowerBank Stations}") String senderName,
                                @Value("${app.mail.enabled:true}") boolean enabled) {
        this.apiKey = apiKey.trim();
        this.secretKey = secretKey.trim();
        this.from = from.trim();
        this.senderName = senderName.trim();
        this.enabled = enabled;
    }

    public void send(String recipient, String recipientName, String subject, String text) {
        send(recipient, recipientName, subject, text, EmailTemplates.notice(subject, text));
    }

    /** Sends the branded HTML version with the plain-text part kept as the fallback. */
    public void send(String recipient, String recipientName, String subject, String text, String html) {
        if (!enabled || apiKey.isBlank() || secretKey.isBlank() || from.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_NOT_CONFIGURED",
                    "Email delivery is not configured. Set MAILJET_API_KEY, MAILJET_SECRET_KEY, and MAIL_FROM.");
        }
        try {
            Map<String, Object> message = Map.of(
                    "From", Map.of("Email", from, "Name", senderName),
                    "To", List.of(Map.of("Email", recipient,
                            "Name", recipientName == null ? "Customer" : recipientName)),
                    "Subject", subject,
                    "TextPart", text,
                    "HTMLPart", html,
                    // Mailjet excludes ungrouped Send API mail from campaign
                    // statistics. Group OTP messages so they are visible there.
                    "CustomCampaign", "PowerBank-OTP");
            Map<String, Object> body = Map.of("Messages", List.of(message));
            Map<?, ?> response = client.post().uri("https://api.mailjet.com/v3.1/send")
                    .headers(headers -> headers.setBasicAuth(apiKey, secretKey))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().body(Map.class);

            // Mailjet may return HTTP 200 while reporting a validation failure for
            // an individual message in Messages[].Status. Treat that as a failure
            // so the API never tells the customer that an OTP email was sent.
            Object messagesValue = response == null ? null : response.get("Messages");
            if (!(messagesValue instanceof List<?> messages) || messages.isEmpty()
                    || !(messages.get(0) instanceof Map<?, ?> firstMessage)) {
                System.err.println("[EMAIL] Mailjet returned an unexpected response (no message result).");
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_DELIVERY_FAILED",
                        "The email service could not deliver this message. Try again later.");
            }

            String status = String.valueOf(firstMessage.get("Status"));
            if (!"success".equalsIgnoreCase(status)) {
                Object errorsValue = firstMessage.get("Errors");
                String providerMessage = errorsValue == null ? "No provider error details" : errorsValue.toString();
                providerMessage = providerMessage.replaceAll("[\\r\\n\\t]+", " ")
                        .replaceAll("\\s{2,}", " ").trim();
                if (providerMessage.length() > 300) providerMessage = providerMessage.substring(0, 300);
                System.err.printf("[EMAIL] Mailjet did not accept the transactional email (status=%s): %s%n",
                        status, providerMessage);
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_DELIVERY_FAILED",
                        "The email service could not deliver this message. Try again later.");
            }
            String messageId = "unknown";
            Object recipientsValue = firstMessage.get("To");
            if (recipientsValue instanceof List<?> recipients && !recipients.isEmpty()
                    && recipients.get(0) instanceof Map<?, ?> firstRecipient) {
                Object id = firstRecipient.get("MessageID");
                if (id != null) messageId = String.valueOf(id);
            }
            System.out.printf("[EMAIL] Mailjet accepted transactional email (status=success, messageId=%s).%n",
                    messageId);
            logCurrentProviderStatus(messageId);
        } catch (RestClientResponseException error) {
            String providerMessage = error.getResponseBodyAsString()
                    .replaceAll("[\\r\\n\\t]+", " ")
                    .replaceAll("\\s{2,}", " ")
                    .trim();
            if (providerMessage.length() > 300) providerMessage = providerMessage.substring(0, 300);
            System.err.printf("[EMAIL] Mailjet rejected transactional email (HTTP %d): %s%n",
                    error.getStatusCode().value(), providerMessage);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_DELIVERY_FAILED",
                    "The email service could not deliver this message. Try again later.");
        } catch (ApiException error) {
            throw error;
        } catch (RuntimeException error) {
            System.err.printf("[EMAIL] Mailjet delivery failed (%s).%n", error.getClass().getSimpleName());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_DELIVERY_FAILED",
                    "The email service could not deliver this message. Try again later.");
        }
    }

    /** Looks up the accepted message without making status lookup a send failure. */
    private void logCurrentProviderStatus(String messageId) {
        if ("unknown".equals(messageId)) return;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                Map<?, ?> response = client.get()
                        .uri("https://api.mailjet.com/v3/REST/message/{id}", messageId)
                        .headers(headers -> headers.setBasicAuth(apiKey, secretKey))
                        .retrieve().body(Map.class);
                Object dataValue = response == null ? null : response.get("Data");
                if (dataValue instanceof List<?> messages && !messages.isEmpty()
                        && messages.get(0) instanceof Map<?, ?> details) {
                    System.out.printf("[EMAIL] Mailjet current message status (messageId=%s): %s.%n",
                            messageId, String.valueOf(details.get("Status")));
                } else {
                    System.out.printf("[EMAIL] Mailjet status lookup returned no record (messageId=%s).%n", messageId);
                }
                return;
            } catch (RestClientResponseException error) {
                if (error.getStatusCode().value() == 404 && attempt < 3) {
                    try {
                        Thread.sleep(1500L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        System.err.printf("[EMAIL] Mailjet status lookup interrupted (messageId=%s).%n", messageId);
                        return;
                    }
                    continue;
                }
                System.err.printf("[EMAIL] Mailjet status lookup failed (HTTP %d, messageId=%s).%n",
                        error.getStatusCode().value(), messageId);
                return;
            } catch (RuntimeException error) {
                System.err.printf("[EMAIL] Mailjet status lookup failed (%s, messageId=%s).%n",
                        error.getClass().getSimpleName(), messageId);
                return;
            }
        }
    }
}
