package com.pickstage.backend.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.pickstage.backend.entity.Notification;
import com.pickstage.backend.entity.Post;
import com.pickstage.backend.entity.User;
import com.pickstage.backend.repository.NotificationRepository;
import com.pickstage.backend.repository.UserRepository;

// 새 회원 가입, 새 커뮤니티 글을 관리자 계정의 사이트 알림에 남긴다 (앱 푸시·웹 푸시는 보내지 않는다).
// 가입·글 저장이 확정된 뒤 따로 돌려서, 알림을 남기지 못해도 가입과 글쓰기는 영향을 받지 않는다.
@Component
public class AdminAlertService {

    private static final Logger log = LoggerFactory.getLogger(AdminAlertService.class);
    private static final int TITLE_PREVIEW_LENGTH = 30;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final Executor executor;

    @Autowired
    public AdminAlertService(NotificationRepository notificationRepository, UserRepository userRepository) {
        this(notificationRepository, userRepository, ForkJoinPool.commonPool());
    }

    // 테스트에서 바로(같은 스레드에서) 실행하도록 실행기를 바꿀 때 쓴다
    AdminAlertService(NotificationRepository notificationRepository, UserRepository userRepository,
            Executor executor) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.executor = executor;
    }

    public void newUser(User user) {
        String nickname = user.getNickname();
        afterCommit(() -> save(user.getId(), null, "새 회원 가입", nickname + "님이 가입했어요."));
    }

    public void newPost(Post post) {
        String title = post.getTitle() == null ? "" : post.getTitle();
        String preview = title.length() > TITLE_PREVIEW_LENGTH
                ? title.substring(0, TITLE_PREVIEW_LENGTH) + "…"
                : title;
        afterCommit(() -> {
            String nickname = userRepository.findById(post.getUserId()).map(User::getNickname).orElse("알 수 없음");
            save(post.getUserId(), post.getId(), "새 커뮤니티 글", nickname + "님이 '" + preview + "' 글을 올렸어요.");
        });
    }

    // 본인이 한 일은 본인에게 알리지 않는다
    private void save(Long actorId, Long postId, String title, String message) {
        LocalDateTime now = LocalDateTime.now();
        List<Notification> alerts = userRepository.findByRoleAndDeletedAtIsNull(User.Role.admin).stream()
                .filter(admin -> !admin.getId().equals(actorId))
                .map(admin -> Notification.builder()
                        .userId(admin.getId())
                        .postId(postId)
                        .type(Notification.Type.admin)
                        .title(title)
                        .message(message)
                        .isSent(true)
                        .isRead(false)
                        .scheduledAt(now)
                        .sentAt(now)
                        .createdAt(now)
                        .build())
                .toList();
        notificationRepository.saveAll(alerts);
    }

    private void afterCommit(Runnable task) {
        Runnable run = () -> executor.execute(() -> {
            try {
                task.run();
            } catch (Exception e) {
                log.warn("관리자 알림을 남기지 못했습니다: {}", e.getClass().getSimpleName());
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    run.run();
                }
            });
        } else {
            run.run();
        }
    }
}
