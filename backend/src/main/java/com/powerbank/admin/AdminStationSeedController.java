package com.powerbank.admin;

import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * The demo network: five hundred stations across Egypt, created on demand and
 * removed again in one action. Nothing here fires on deploy.
 */
@RestController
@RequestMapping("/api/admin/stations/seed")
public class AdminStationSeedController {

    private final AdminAccess access;
    private final StationSeedService seed;

    public AdminStationSeedController(AdminAccess access, StationSeedService seed) {
        this.access = access;
        this.seed = seed;
    }

    private void owner(Authentication auth) {
        access.requireSuperAdmin(CurrentUser.id(auth));
    }

    /** What the seed would create, without touching the database. */
    @GetMapping("/preview")
    public Map<String, Object> preview(Authentication auth) {
        owner(auth);
        return seed.preview();
    }

    /** How much of the seed is in the database right now. */
    @GetMapping
    public Map<String, Object> status(Authentication auth,
                                      @RequestParam(defaultValue = StationSeedService.DEFAULT_KEY) String key) {
        owner(auth);
        return seed.status(key);
    }

    /** Creates the stations and their power banks. Running it twice does nothing the second time. */
    @PostMapping
    public Map<String, Object> run(Authentication auth,
                                   @RequestParam(defaultValue = StationSeedService.DEFAULT_KEY) String key) {
        owner(auth);
        return seed.seed(key);
    }

    /** Removes every station and power bank the seed created, and nothing else. */
    @DeleteMapping
    public Map<String, Object> remove(Authentication auth,
                                      @RequestParam(defaultValue = StationSeedService.DEFAULT_KEY) String key) {
        owner(auth);
        return seed.remove(key);
    }
}
