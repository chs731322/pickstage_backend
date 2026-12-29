package com.pickstage.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "festivals")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Festival {

    // 취소 상태를 담는 칸이 따로 없어서, 제목 앞의 이 표시로 취소된 공연을 구분한다
    public static final String CANCELLED_PREFIX = "[개최 취소]";

    public boolean isCancelled() {
        return title != null && title.startsWith(CANCELLED_PREFIX);
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "festival_id")
    private Long id;

    private String title;
    private String description;

    @Column(name = "venue_name")
    private String venueName;

    // 지역을 돌며 하는 공연은 공연마다 따로 두고, 이 이름이 같은 것끼리 한 투어로 묶는다
    @Column(name = "tour_name")
    private String tourName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_id")
    private Venue venue;

    private String address;
    private String region;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "ticket_open_date")
    private LocalDateTime ticketOpenDate;

    @Column(name = "poster_url")
    private String posterUrl;

    @Column(name = "booking_url")
    private String bookingUrl;

    private String genre;

    @Builder.Default
    @Column(name = "view_count")
    private int viewCount = 0;

    @Builder.Default
    @Column(name = "bookmark_count")
    private int bookmarkCount = 0;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    public void incrementViewCount() {
        this.viewCount++;
    }

    public void incrementBookmarkCount() {
        this.bookmarkCount++;
    }

    public void decrementBookmarkCount() {
        this.bookmarkCount--;
    }
}
