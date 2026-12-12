package com.pickstage.backend.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// KOPIS에서 찾은, 아직 우리 사이트에 없는 공연. 관리자가 확인해서 등록하거나 제외한다.
@Entity
@Table(name = "festival_candidates")
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class FestivalCandidate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String kopisId;
    private String title;
    private LocalDate startDate;
    private LocalDate endDate;
    private String venueName;
    private String area;
    private String posterUrl;

    // 왜 골랐는지: KOPIS가 축제로 표시했거나, 우리 DB의 아티스트가 나온다 (이름은 쉼표로 이어 적는다)
    private boolean festival;
    private String matchedArtists;

    // 같은 날 같은 공연장에 이미 등록한 공연 (중복인지 확인하라는 표시)
    private Long similarFestivalId;

    @Enumerated(EnumType.STRING)
    private Status status;

    private LocalDateTime createdAt;
    private LocalDateTime handledAt;
    private Long handledBy;

    public void handle(Status result, Long adminId) {
        this.status = result;
        this.handledBy = adminId;
        this.handledAt = LocalDateTime.now();
    }

    // 확인 대기 / 등록함 / 제외함
    public enum Status {
        PENDING, REGISTERED, DISMISSED
    }
}
