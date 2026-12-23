package com.networthtracker.backend.controller;

import com.networthtracker.backend.dto.NetWorthSnapshotResponse;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.service.NetWorthSnapshotService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// the /snapshots endpoints (login required).
@RestController
@RequestMapping("/api/v1/snapshots")
public class NetWorthSnapshotController {

    private final NetWorthSnapshotService snapshotService;

    public NetWorthSnapshotController(NetWorthSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    /**
     * POST /snapshots — "Save Snapshot": freeze today's figures for the caller
     * (200 OK). No request body and no date to pass: a snapshot is always of
     * today, because a backdated row computed from today's holdings would be a
     * fabrication sitting in the one table the app treats as fact.
     *
     * 200 rather than 201, because pressing it twice in a day rewrites the same
     * row rather than creating a second one — "make sure today's snapshot is
     * current", not "create a snapshot".
     */
    @PostMapping
    public ResponseEntity<NetWorthSnapshotResponse> save(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(snapshotService.snapshotFor(user));
    }
}
