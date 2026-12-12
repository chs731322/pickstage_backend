package com.pickstage.backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.pickstage.backend.dto.FestivalCandidateDraftResponse;
import com.pickstage.backend.entity.FestivalCandidate;
import com.pickstage.backend.global.response.ApiResponse;
import com.pickstage.backend.service.FestivalDiscoveryService;

// 관리자: KOPIS에서 찾은 새 공연 후보 (확인 -> 등록 폼 채우기 또는 제외). 찾기는 정보 갱신의 자동 확인이 함께 한다.
@RestController
@RequestMapping("/api/admin/festival-candidates")
public class AdminFestivalCandidateController {

    private final FestivalDiscoveryService discoveryService;

    public AdminFestivalCandidateController(FestivalDiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<FestivalCandidate>>> getPending(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(ApiResponse.success(discoveryService.getPending(userId)));
    }

    @GetMapping("/{id}/draft")
    public ResponseEntity<ApiResponse<FestivalCandidateDraftResponse>> getDraft(@AuthenticationPrincipal Long userId,
            @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(discoveryService.getDraft(userId, id)));
    }

    @PostMapping("/{id}/registered")
    public ResponseEntity<ApiResponse<Void>> markRegistered(@AuthenticationPrincipal Long userId, @PathVariable Long id) {
        discoveryService.markRegistered(userId, id);
        return ResponseEntity.ok(ApiResponse.success("등록한 것으로 표시했어요."));
    }

    @PostMapping("/{id}/dismiss")
    public ResponseEntity<ApiResponse<Void>> dismiss(@AuthenticationPrincipal Long userId, @PathVariable Long id) {
        discoveryService.dismiss(userId, id);
        return ResponseEntity.ok(ApiResponse.success("목록에서 제외했어요."));
    }
}
