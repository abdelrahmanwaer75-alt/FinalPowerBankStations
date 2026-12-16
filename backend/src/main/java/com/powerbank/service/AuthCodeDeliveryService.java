package com.powerbank.service;

import com.powerbank.entity.AuthTokenPurpose;
import com.powerbank.entity.UserAccount;
import org.springframework.stereotype.Service;

@Service
public class AuthCodeDeliveryService {

    private final EmailDeliveryService email;

    public AuthCodeDeliveryService(EmailDeliveryService email) {
        this.email = email;
    }

    public void deliver(UserAccount user, AuthTokenPurpose purpose, String code) {
        String action = purpose == AuthTokenPurpose.RESET_PASSWORD ? "password recovery" : "account verification";
        email.send(user.getEmail(), user.getFullName(), "PowerBank Stations " + action + " code",
                "Your " + action + " code is: " + code
                        + "\n\nThe code expires in 10 minutes. If you did not request it, you can ignore this email.");
    }
}
