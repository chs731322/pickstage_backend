package com.pickstage.backend.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.pickstage.backend.dto.AdminUserActivityResponse;
import com.pickstage.backend.global.response.ApiResponse;
import com.pickstage.backend.service.AdminUserActivityService;

@RestController
public class AdminUserActivityController {

    private final AdminUserActivityService service;

    public AdminUserActivityController(AdminUserActivityService service) {
        this.service = service;
    }

    @GetMapping("/api/admin/users/{id}/activity")
    public ResponseEntity<ApiResponse<AdminUserActivityResponse>> getActivity(
            @AuthenticationPrincipal Long userId, @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.getActivity(userId, id)));
    }
}
