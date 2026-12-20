package com.powerbank.admin;

import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
public class AdminCustomersController implements IAdminCustomersController {

    private final IAdminCustomersService customers;

    public AdminCustomersController(IAdminCustomersService customers) {
        this.customers = customers;
    }

    /** Removes a customer account that has no history. The owner's own decision, nobody else's. */
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(Authentication auth, @PathVariable long id) {
        return customers.delete(CurrentUser.id(auth), id);
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(Authentication auth,
                                 @RequestParam(required = false) String search,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "25") int size) {
        return customers.overview(CurrentUser.id(auth), search, page, size);
    }
}
