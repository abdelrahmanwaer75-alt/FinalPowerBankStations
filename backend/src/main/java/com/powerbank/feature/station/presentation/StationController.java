package com.powerbank.feature.station.presentation;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.powerbank.feature.station.presentation.AvailabilityResponse;
import com.powerbank.feature.station.presentation.StationResponse;
import com.powerbank.feature.station.domain.StationService;

@RestController
@RequestMapping("/api/stations")
public class StationController {

    private final StationService stations;

    public StationController(StationService stations) {
        this.stations = stations;
    }

    @GetMapping
    List<StationResponse> list() {
        return stations.listActive();
    }

    @GetMapping("/nearby")
    List<StationResponse> nearby(@RequestParam double lat, @RequestParam double lng,
                                 @RequestParam(defaultValue = "5") double radiusKm) {
        return stations.nearby(lat, lng, radiusKm);
    }

    @GetMapping("/{id}")
    StationResponse get(@PathVariable Long id) {
        return stations.getActive(id);
    }

    @GetMapping("/{id}/availability")
    AvailabilityResponse availability(@PathVariable Long id) {
        return stations.availability(id);
    }
}
