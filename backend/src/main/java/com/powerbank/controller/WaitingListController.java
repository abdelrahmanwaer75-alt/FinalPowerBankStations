package com.powerbank.controller;
import com.powerbank.service.IWaitingListService;

import java.util.List;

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

import com.powerbank.dto.JoinWaitlistRequest;
import com.powerbank.dto.WaitingListResponse;
import com.powerbank.security.CurrentUser;
import com.powerbank.service.WaitingListService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/waitlist")
public class WaitingListController {

    private final IWaitingListService waitingList;

    public WaitingListController(IWaitingListService waitingList) {
        this.waitingList = waitingList;
    }

    @PostMapping
    ResponseEntity<WaitingListResponse> join(Authentication auth, @Valid @RequestBody JoinWaitlistRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(waitingList.join(CurrentUser.id(auth), req.stationId()));
    }

    @GetMapping
    List<WaitingListResponse> mine(Authentication auth) {
        return waitingList.mine(CurrentUser.id(auth));
    }

    @DeleteMapping("/{id}")
    WaitingListResponse leave(Authentication auth, @PathVariable Long id) {
        return waitingList.leave(CurrentUser.id(auth), id);
    }
}
