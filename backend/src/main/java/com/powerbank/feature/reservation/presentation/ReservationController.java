package com.powerbank.feature.reservation.presentation;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.powerbank.feature.reservation.presentation.CreateReservationRequest;
import com.powerbank.feature.reservation.presentation.ReservationResponse;
import com.powerbank.security.CurrentUser;
import com.powerbank.feature.reservation.domain.ReservationService;

import jakarta.validation.Valid;
import com.powerbank.feature.station.data.PowerBank;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationService reservations;

    public ReservationController(ReservationService reservations) {
        this.reservations = reservations;
    }

    @PostMapping
    ResponseEntity<ReservationResponse> create(Authentication auth, @Valid @RequestBody CreateReservationRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reservations.create(CurrentUser.id(auth), req.stationId(),
                        req.durationMinutes() == null ? ReservationService.HOLD_MINUTES : req.durationMinutes()));
    }

    @GetMapping("/active")
    java.util.List<ReservationResponse> active(Authentication auth) {
        return reservations.activeHolds(CurrentUser.id(auth));
    }

    @GetMapping("/{id}")
    ReservationResponse get(Authentication auth, @PathVariable Long id) {
        return reservations.get(CurrentUser.id(auth), id);
    }

    /** Cancels a held reservation and returns the PowerBank to the pool. */
    @DeleteMapping("/{id}")
    ReservationResponse cancel(Authentication auth, @PathVariable Long id) {
        return reservations.cancel(CurrentUser.id(auth), id);
    }
}
