package com.powerbank.service;

import com.powerbank.entity.AuthTokenPurpose;
import com.powerbank.entity.UserAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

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
        if (devConsoleFallback) {
            System.out.printf("[DEV OTP] purpose=%s code=%s expiresIn=10m%n", action, code);
            return;
        }
        email.send(user.getEmail(), user.getFullName(), "PowerBank Stations " + action + " code",
                "Your " + action + " code is: " + code
                        + "\n\nThe code expires in 10 minutes. If you did not request it, you can ignore this email.");
    }
}
