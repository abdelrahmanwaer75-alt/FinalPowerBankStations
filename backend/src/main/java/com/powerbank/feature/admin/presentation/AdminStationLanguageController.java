package com.powerbank.feature.admin.presentation;

import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import com.powerbank.feature.admin.domain.AdminAccess;
import com.powerbank.feature.admin.domain.StationLanguageService;

/**
 * One action that writes the missing language onto the stations that were here
 * before the site spoke two languages. Safe to run again.
 */
@RestController
@RequestMapping("/api/admin/stations/languages")
public class AdminStationLanguageController {

    private final AdminAccess access;
    private final StationLanguageService languages;

    public AdminStationLanguageController(AdminAccess access, StationLanguageService languages) {
        this.access = access;
        this.languages = languages;
    }

    @GetMapping
    public Map<String, Object> coverage(Authentication auth) {
        access.requireSuperAdmin(CurrentUser.id(auth));
        return languages.coverage();
    }

    @PostMapping("/fill")
    public Map<String, Object> fill(Authentication auth) {
        access.requireSuperAdmin(CurrentUser.id(auth));
        return languages.fillExisting();
    }
}
