package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import com.pickstage.backend.dto.AdminUserActivityResponse;
import com.pickstage.backend.dto.AdminUserActivityResponse.Item;
import com.pickstage.backend.entity.Comment;
import com.pickstage.backend.entity.Post;
import com.pickstage.backend.entity.Report;
import com.pickstage.backend.entity.User;
import com.pickstage.backend.repository.ArtistRepository;
import com.pickstage.backend.repository.BookmarkRepository;
import com.pickstage.backend.repository.CommentRepository;
import com.pickstage.backend.repository.FestivalRepository;
import com.pickstage.backend.repository.InterestArtistRepository;
import com.pickstage.backend.repository.PostLikeRepository;
import com.pickstage.backend.repository.PostRepository;
import com.pickstage.backend.repository.ReportRepository;
import com.pickstage.backend.repository.UserRepository;
import com.pickstage.backend.repository.VenueRepository;
import com.pickstage.backend.repository.VenueReviewRepository;

class AdminUserActivityServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PostRepository postRepository = mock(PostRepository.class);
    private final CommentRepository commentRepository = mock(CommentRepository.class);
    private final ReportRepository reportRepository = mock(ReportRepository.class);
    private final AdminUserActivityService service = new AdminUserActivityService(userRepository, postRepository,
            commentRepository, mock(VenueReviewRepository.class), mock(BookmarkRepository.class),
            mock(InterestArtistRepository.class), mock(PostLikeRepository.class), reportRepository,
            mock(FestivalRepository.class), mock(ArtistRepository.class), mock(VenueRepository.class));

    @BeforeEach
    void users() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, User.Role.admin)));
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, User.Role.user)));
    }

    @Test
    void 관리자가_아니면_볼_수_없다() {
        assertThrows(AccessDeniedException.class, () -> service.getActivity(5L, 1L));
    }

    @Test
    void 최근_것부터_섞어서_보여주고_삭제한_내용은_감춘다() {
        Post post = Post.builder().id(7L).userId(5L).category(Post.Category.free).title("후기")
                .content("좋았어요 ![사진](https://a/b.png)").createdAt(at(1)).build();
        Comment deleted = Comment.builder().id(9L).userId(5L).postId(7L).content("지운 말")
                .createdAt(at(3)).deletedAt(at(4)).build();
        when(postRepository.findTop100ByUserIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(post));
        when(postRepository.findAllById(List.of(7L))).thenReturn(List.of(post));
        when(commentRepository.findTop100ByUserIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(deleted));

        AdminUserActivityResponse response = service.getActivity(1L, 5L);

        Item comment = response.items().get(0);
        assertEquals("comment", comment.type());
        assertNull(comment.detail());
        assertEquals("삭제함", comment.state());
        Item written = response.items().get(1);
        assertEquals("좋았어요 [사진]", written.detail());
        assertEquals("/community/7", written.link());
    }

    @Test
    void 이_회원의_글에_들어온_신고도_보여준다() {
        when(postRepository.findIdsByUserId(5L)).thenReturn(List.of(7L));
        when(reportRepository.findByTargetTypeAndTargetIdIn(Report.TargetType.POST, List.of(7L)))
                .thenReturn(List.of(Report.builder().id(1L).reporterId(8L).targetType(Report.TargetType.POST)
                        .targetId(7L).reason(Report.Reason.SPAM).status(Report.Status.PENDING).createdAt(at(2))
                        .build()));

        AdminUserActivityResponse response = service.getActivity(1L, 5L);

        assertEquals("게시글 신고받음 (스팸·광고)", response.items().get(0).title());
        assertEquals("처리 전", response.items().get(0).state());
        assertEquals(1L, response.counts().get("reported"));
    }

    private static LocalDateTime at(int hour) {
        return LocalDateTime.of(2026, 12, 30, hour, 0);
    }

    private static User user(Long id, User.Role role) {
        return User.builder().id(id).email(id + "@pickstage.local").nickname("회원" + id).role(role).build();
    }
}
