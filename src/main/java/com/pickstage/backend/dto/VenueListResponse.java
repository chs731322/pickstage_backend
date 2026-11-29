package com.pickstage.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VenueListResponse {
    private Long id;
    private String name;
    private String address;
    private String region;
    private String image;

    // 예정(진행 중 포함) 공연 수, 가장 가까운 공연, 포스터 최대 3장
    private int upcomingCount;
    private String nextTitle;
    private java.time.LocalDate nextStartDate;
    private java.util.List<String> posters;
}
