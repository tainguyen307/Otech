package com.vn.otech.report.controller;

import com.vn.otech.report.dto.ReportRequest;
import com.vn.otech.report.dto.ReportResponse;
import com.vn.otech.report.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<ReportResponse> createReport(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody ReportRequest request) {
        ReportResponse report = reportService.createReport(principal.getUsername(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(report);
    }
}
