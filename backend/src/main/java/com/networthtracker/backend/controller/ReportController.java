package com.networthtracker.backend.controller;

import com.networthtracker.backend.dto.BudgetReportResponse;
import com.networthtracker.backend.dto.NetWorthReportResponse;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.service.BudgetReportService;
import com.networthtracker.backend.service.NetWorthReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

// the /reports endpoints (login required).
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final BudgetReportService budgetReportService;
    private final NetWorthReportService netWorthReportService;

    public ReportController(BudgetReportService budgetReportService,
                            NetWorthReportService netWorthReportService) {
        this.budgetReportService = budgetReportService;
        this.netWorthReportService = netWorthReportService;
    }

    // GET /reports/budget?month=2026-09-01 — everything the dashboard draws
    @GetMapping("/budget")
    public ResponseEntity<BudgetReportResponse> getBudgetReport(
            Authentication authentication,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate month) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(budgetReportService.buildReport(user, month));
    }

    /**
     * GET /reports/networth — every snapshot the user has, oldest first, for the
     * net worth over time chart (200 OK, an empty series for someone who has not
     * collected one yet).
     *
     * No range parameters: the chart is more use when it can show the whole
     * history by default, and even a user who saves one by hand every day builds
     * a few hundred rows a year, not a few thousand. Each point is converted at
     * the rates of its own date, which is the whole point of the endpoint.
     */
    @GetMapping("/networth")
    public ResponseEntity<NetWorthReportResponse> getNetWorthReport(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(netWorthReportService.buildReport(user));
    }
}
