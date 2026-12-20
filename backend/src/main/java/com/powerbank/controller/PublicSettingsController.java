package com.powerbank.controller;
import com.powerbank.admin.ISettingsService;
import com.powerbank.admin.SettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;
@RestController
@RequestMapping("/api/settings")
public class PublicSettingsController {
    private final ISettingsService settings;
    public PublicSettingsController(ISettingsService settings) { this.settings = settings; }
    @GetMapping("/public") Map<String, String> publicSettings() { return settings.publicSettings(); }
}
