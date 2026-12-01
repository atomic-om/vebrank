package com.vebrank.controller;

import com.vebrank.dto.report.CompareDomainsRequest;
import com.vebrank.dto.report.CreateReportRequest;
import com.vebrank.dto.report.DomainCompareResponse;
import com.vebrank.dto.report.ReportHistoryResponse;
import com.vebrank.dto.report.ReportSummaryResponse;
import com.vebrank.entity.User;
import com.vebrank.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@Tag(name = "Reports", description = "User-scoped domain tracking reports, history, and comparisons")
public class ReportController {

    private final ReportService reportService;

    @PostMapping
    @Operation(summary = "Create a tracked report for a domain")
    public ResponseEntity<ReportSummaryResponse> createReport(
            @Valid @RequestBody CreateReportRequest request,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reportService.createReport(request, user));
    }

    @GetMapping
    @Operation(summary = "List all tracked domain reports for the authenticated user")
    public ResponseEntity<List<ReportSummaryResponse>> listReports(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(reportService.listReports(user));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a tracked domain report owned by the authenticated user")
    public ResponseEntity<Void> deleteReport(
            @PathVariable Long id,
            @AuthenticationPrincipal User user
    ) {
        reportService.deleteReport(id, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/refresh")
    @Operation(summary = "Force-refresh metrics for a tracked domain report")
    public ResponseEntity<ReportSummaryResponse> refreshReport(
            @PathVariable Long id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(reportService.refreshReport(id, user));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Get historical metric snapshots for a tracked domain report")
    public ResponseEntity<ReportHistoryResponse> getHistory(
            @PathVariable Long id,
            @RequestParam(defaultValue = "90") int days,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(reportService.getHistory(id, days, user));
    }

    @PostMapping("/compare")
    @Operation(summary = "Compare ranking metrics and keyword gaps between two domains")
    public ResponseEntity<DomainCompareResponse> compareDomains(
            @Valid @RequestBody CompareDomainsRequest request
    ) {
        return ResponseEntity.ok(reportService.compareDomains(request));
    }
}
