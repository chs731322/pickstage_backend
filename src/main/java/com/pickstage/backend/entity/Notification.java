package com.pickstage.backend.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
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

@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "festival_id")
    private Long festivalId;

    // 댓글 알림처럼 게시글과 연결된 알림일 때만 값이 있다
    @Column(name = "post_id")
    private Long postId;

    @Enumerated(EnumType.STRING)
    private Type type;

    private String title;

    private String message;

    @Column(name = "is_sent")
    private boolean isSent;

    @Column(name = "is_read")
    private boolean isRead;

    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    public enum Type {
        ticket_open, concert_day, custom, comment, cancelled, admin
    }

    public void markAsRead() {
        this.isRead = true;
    }

    public void markAsSent() {
        this.isSent = true;
        this.sentAt = LocalDateTime.now();
    }
}
