package com.powerbank.shared;

import java.util.UUID;

/** The short readable references the site prints on rentals, returns and reservations. */
public final class References {

    private References() { }

    public static String of(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }
}
