package com.pickstage.backend.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

// 관리자 화면의 회원 한 명 활동 내역. counts는 종류별 전체 개수, items는 종류마다 최근 100개까지를 시간순으로 섞은 것.
public record AdminUserActivityResponse(Member user, Map<String, Long> counts, List<Item> items) {

    public record Member(Long id, String email, String nickname, String role, LocalDateTime createdAt,
            boolean withdrawn, boolean banned) {
    }

    // type: post, comment, review, bookmark, artist, like, report(한 신고), reported(받은 신고)
    // link: 웹에서 열 주소 (없으면 null), state: "삭제함"·"숨김"·처리 상태 (없으면 null)
    public record Item(String type, LocalDateTime at, String title, String detail, String link, String state) {
    }
}
