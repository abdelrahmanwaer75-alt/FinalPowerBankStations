package com.powerbank.feature.auth.domain;

import com.powerbank.feature.auth.data.AuthTokenPurpose;
import com.powerbank.feature.customer.data.UserAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.powerbank.shared.email.EmailDeliveryService;
import com.powerbank.shared.email.EmailTemplates;
import com.powerbank.feature.station.data.PowerBank;

@Service
public class AuthCodeDeliveryService {

    private final EmailDeliveryService email;
    private final boolean devConsoleFallback;

    public AuthCodeDeliveryService(EmailDeliveryService email,
                                   @Value("${app.mail.dev-console-fallback:false}") boolean devConsoleFallback) {
        this.email = email;
        this.devConsoleFallback = devConsoleFallback;
    }

    public void deliver(UserAccount user, AuthTokenPurpose purpose, String code) {
        String action = purpose == AuthTokenPurpose.RESET_PASSWORD ? "password recovery" : "account verification";
        deliverTo(user.getEmail(), user.getFullName(), action, code);
    }

    /** Same delivery path, for a signup that has no account row yet. */
    public void deliverTo(String address, String name, String action, String code) {
        if (devConsoleFallback) {
            System.out.printf("[DEV OTP] purpose=%s code=%s expiresIn=10m%n", action, code);
            return;
        }
        String subject = "PowerBank Stations " + action + " code";
        String text = "Your " + action + " code is: " + code
                + "\n\nThe code expires in 10 minutes. If you did not request it, you can ignore this email.";
        String html = EmailTemplates.code(
                "Your " + action + " code",
                "Enter this code to finish your " + action + ". It works once and expires in 10 minutes.",
                code,
                "If you did not ask for this, you can ignore the email. Your account stays as it is.");
        email.send(address, name, subject, text, html);
    }
}
