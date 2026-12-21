package com.powerbank.feature.admin.presentation;

import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import com.powerbank.feature.admin.domain.AdminAccess;
import com.powerbank.feature.admin.domain.StationSeedService;
import com.powerbank.feature.admin.domain.StationThinningService;

/**
 * The demo network: five hundred stations across Egypt, created on demand and
 * removed again in one action. Nothing here fires on deploy.
 */
@RestController
@RequestMapping("/api/admin/stations/seed")
public class AdminStationSeedController {

    private final AdminAccess access;
    private final StationSeedService seed;
    private final StationThinningService thinning;

    public AdminStationSeedController(AdminAccess access, StationSeedService seed,
                                      StationThinningService thinning) {
        this.access = access;
        this.seed = seed;
        this.thinning = thinning;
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

    /** What a cut to this many stations would remove, per city, without touching anything. */
    @GetMapping("/thin/preview")
    public Map<String, Object> thinPreview(Authentication auth,
                                           @RequestParam(defaultValue = "500") int target) {
        owner(auth);
        return thinning.preview(target);
    }

    /**
     * Cuts the demo network down to this many stations in one transaction. A
     * station with any live record, or one a person entered, is never removed;
     * if those alone exceed the target the call stops and says the real floor.
     */
    @PostMapping("/thin")
    public Map<String, Object> thin(Authentication auth,
                                    @RequestParam(defaultValue = "500") int target,
                                    @RequestParam(defaultValue = "false") boolean confirm) {
        owner(auth);
        if (!confirm) {
            return thinning.preview(target);
        }
        return thinning.apply(target);
    }

    /** Removes every station and power bank the seed created, and nothing else. */
    @DeleteMapping
    public Map<String, Object> remove(Authentication auth,
                                      @RequestParam(defaultValue = StationSeedService.DEFAULT_KEY) String key) {
        owner(auth);
        return seed.remove(key);
    }
}
