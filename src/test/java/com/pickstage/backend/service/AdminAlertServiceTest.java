package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.pickstage.backend.entity.Notification;
import com.pickstage.backend.entity.Post;
import com.pickstage.backend.entity.User;
import com.pickstage.backend.repository.NotificationRepository;
import com.pickstage.backend.repository.UserRepository;

class AdminAlertServiceTest {

    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AdminAlertService service = new AdminAlertService(notificationRepository, userRepository,
            Runnable::run);

    @BeforeEach
    void admins() {
        when(userRepository.findByRoleAndDeletedAtIsNull(User.Role.admin))
                .thenReturn(List.of(user(1L, "관리자1"), user(2L, "관리자2")));
    }

    @AfterEach
    void clear() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void 가입하면_관리자마다_읽지_않은_알림을_남긴다() {
        service.newUser(user(10L, "새친구"));

        List<Notification> saved = saved();
        assertEquals(List.of(1L, 2L), saved.stream().map(Notification::getUserId).toList());
        assertEquals("새친구님이 가입했어요.", saved.get(0).getMessage());
        assertEquals(Notification.Type.admin, saved.get(0).getType());
        assertNull(saved.get(0).getPostId());
    }

    @Test
    void 글_알림은_글로_이어지고_글쓴_관리자에게는_보내지_않는다() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "관리자1")));
        Post post = Post.builder().id(7L).userId(1L).title("가".repeat(40)).build();

        service.newPost(post);

        List<Notification> saved = saved();
        assertEquals(List.of(2L), saved.stream().map(Notification::getUserId).toList());
        assertEquals(7L, saved.get(0).getPostId());
        assertEquals("관리자1님이 '" + "가".repeat(30) + "…' 글을 올렸어요.", saved.get(0).getMessage());
    }

    @Test
    void 트랜잭션_중에는_커밋된_뒤에_남긴다() {
        TransactionSynchronizationManager.initSynchronization();

        service.newUser(user(10L, "새친구"));
        verify(notificationRepository, never()).saveAll(any());

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertEquals(2, saved().size());
    }

    @Test
    void 저장에_실패해도_예외를_밖으로_던지지_않는다() {
        when(notificationRepository.saveAll(any())).thenThrow(new IllegalStateException("fail"));

        service.newUser(user(10L, "새친구"));
    }

    @SuppressWarnings("unchecked")
    private List<Notification> saved() {
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    private static User user(Long id, String nickname) {
        return User.builder().id(id).nickname(nickname).role(User.Role.admin).build();
    }
}
