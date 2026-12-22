package com.powerbank.feature.rental.presentation;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.powerbank.feature.rental.presentation.RentalResponse;
import com.powerbank.feature.rental.presentation.ExtendRentalRequest;
import com.powerbank.feature.rental.presentation.StartRentalRequest;
import com.powerbank.security.CurrentUser;
import com.powerbank.feature.rental.domain.RentalService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/rentals")
public class RentalController {

    private final RentalService rentals;

    public RentalController(RentalService rentals) {
        this.rentals = rentals;
    }

    @PostMapping("/start")
    ResponseEntity<RentalResponse> start(Authentication auth, @Valid @RequestBody StartRentalRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(rentals.start(CurrentUser.id(auth), req.reservationId(), req.hours()));
    }

    /** Buys more hours on a rental that is still running, at the same hourly price. */
    @PostMapping("/{id}/extend")
    RentalResponse extend(Authentication auth, @PathVariable Long id, @Valid @RequestBody ExtendRentalRequest req) {
        return rentals.extend(CurrentUser.id(auth), id, req.hours());
    }

    @GetMapping
    List<RentalResponse> history(Authentication auth) {
        return rentals.history(CurrentUser.id(auth));
    }

    @GetMapping("/active")
    List<RentalResponse> active(Authentication auth) {
        return rentals.active(CurrentUser.id(auth));
    }

    @GetMapping("/{id}")
    RentalResponse get(Authentication auth, @PathVariable Long id) {
        return rentals.get(CurrentUser.id(auth), id);
    }
}
