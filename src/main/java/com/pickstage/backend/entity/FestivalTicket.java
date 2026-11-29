package com.pickstage.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "festival_tickets")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FestivalTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "festival_id")
    private Festival festival;

    private String label;

    @Column(name = "vendor_name")
    private String vendorName;

    private Integer price;

    @Column(name = "booking_url")
    private String bookingUrl;

    @Column(name = "open_at")
    private LocalDateTime openAt;

    @Column(name = "sort_order")
    private int sortOrder;

    // 새 정보로 덮어쓴다. 새 값이 비어 있는 칸은 지금 값을 그대로 둔다 (순서는 바꾸지 않는다)
    public void overwrite(String label, String vendorName, Integer price, String bookingUrl, LocalDateTime openAt) {
        if (label != null && !label.isBlank()) {
            this.label = label;
        }
        if (vendorName != null && !vendorName.isBlank()) {
            this.vendorName = vendorName;
        }
        if (price != null) {
            this.price = price;
        }
        if (bookingUrl != null && !bookingUrl.isBlank()) {
            this.bookingUrl = bookingUrl;
        }
        if (openAt != null) {
            this.openAt = openAt;
        }
    }
}
