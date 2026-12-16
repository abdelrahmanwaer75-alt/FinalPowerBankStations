package com.powerbank.service;

import com.powerbank.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/** Sends transactional mail through Brevo's official SMTP API. Secrets come only from environment config. */
@Service
public class EmailDeliveryService {
    private final RestClient client = RestClient.create();
    private final String apiKey;
    private final String from;
    private final String senderName;
    private final boolean enabled;
    private final boolean devConsoleFallback;

    public EmailDeliveryService(@Value("${app.mail.api-key:}") String apiKey,
                                @Value("${app.mail.from:}") String from,
                                @Value("${app.mail.sender-name:PowerBank Stations}") String senderName,
                                @Value("${app.mail.enabled:true}") boolean enabled,
                                @Value("${app.mail.dev-console-fallback:false}") boolean devConsoleFallback) {
        this.apiKey = apiKey.trim();
        this.from = from.trim();
        this.senderName = senderName.trim();
        this.enabled = enabled;
        this.devConsoleFallback = devConsoleFallback;
    }

    public void send(String recipient, String recipientName, String subject, String text) {
        if (!enabled || apiKey.isBlank() || from.isBlank()) {
            if (devConsoleFallback) {
                System.out.printf("[DEV EMAIL] To: %s | Subject: %s%n%s%n", recipient, subject, text);
                return;
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_NOT_CONFIGURED",
                    "Email delivery is not configured. Set BREVO_API_KEY and MAIL_FROM to a verified sender.");
        }
        Map<String, Object> body = Map.of(
                "sender", Map.of("name", senderName, "email", from),
                "to", List.of(Map.of("email", recipient, "name", recipientName == null ? "Customer" : recipientName)),
                "subject", subject,
                "textContent", text);
        try {
            client.post().uri("https://api.brevo.com/v3/smtp/email")
                    .header("api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().toBodilessEntity();
        } catch (RestClientResponseException error) {
            System.err.printf("[EMAIL] Provider rejected transactional email (HTTP %d).%n", error.getStatusCode().value());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_DELIVERY_FAILED",
                    "The email service could not deliver this message. Try again later.");
        } catch (RuntimeException error) {
            System.err.println("[EMAIL] Transactional email could not be delivered.");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_DELIVERY_FAILED",
                    "The email service could not deliver this message. Try again later.");
        }
    }
}
