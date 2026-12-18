package com.powerbank.admin;

import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * The customer book: every registered customer with what they spent, what they have
 * left, and their points. The owner's eyes only.
 */
@RestController
@RequestMapping("/api/admin/customers")
public class AdminCustomersController {

    private final AdminCustomersService customers;

    public AdminCustomersController(AdminCustomersService customers) {
        this.customers = customers;
    }

    @GetMapping("/overview")
    Map<String, Object> overview(Authentication auth,
                                 @RequestParam(required = false) String search,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "25") int size) {
        return customers.overview(CurrentUser.id(auth), search, page, size);
    }
}
