package com.pickstage.backend.dto;

// 새 공연 후보로 등록 폼을 채울 때 쓰는 값
public record FestivalCandidateDraftResponse(Long candidateId, String posterImage, FestivalDraftResponse result) {
}
