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
        String action = purpose == AuthTokenPurpose.RESET_PASSWORD ? "استرجاع كلمة السر" : "تأكيد الحساب";
        deliverTo(user.getEmail(), user.getFullName(), action, code);
    }

    /** Same delivery path, for a signup that has no account row yet. */
    public void deliverTo(String address, String name, String action, String code) {
        if (devConsoleFallback) {
            System.out.printf("[DEV OTP] purpose=%s code=%s expiresIn=10m%n", action, code);
            return;
        }
        String subject = "محطات الباور بانك — كود " + action;
        String text = "كود " + action + " هو: " + code
                + "\n\nالكود صالح 10 دقايق. لو مطلبتوش، تجاهل الرسالة.";
        String html = EmailTemplates.code(
                "كود " + action,
                "اكتب الكود ده عشان تكمّل " + action + ". الكود بيشتغل مرة واحدة ومدته 10 دقايق.",
                code,
                "لو مطلبتش الكود، تجاهل الرسالة. حسابك هيفضل زي ما هو.");
        email.send(address, name, subject, text, html);
    }
}
