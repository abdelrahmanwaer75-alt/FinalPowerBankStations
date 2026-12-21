package com.powerbank.feature.settings.presentation;
import com.powerbank.feature.admin.domain.SettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;
@RestController
@RequestMapping("/api/settings")
public class PublicSettingsController {
    private final SettingsService settings;
    public PublicSettingsController(SettingsService settings) { this.settings = settings; }
    @GetMapping("/public") Map<String, String> publicSettings() { return settings.publicSettings(); }
}
