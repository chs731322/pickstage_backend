package com.pickstage.backend.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pickstage.backend.dto.AdminUserActivityResponse;
import com.pickstage.backend.dto.AdminUserActivityResponse.Item;
import com.pickstage.backend.dto.AdminUserActivityResponse.Member;
import com.pickstage.backend.entity.Artist;
import com.pickstage.backend.entity.Bookmark;
import com.pickstage.backend.entity.Comment;
import com.pickstage.backend.entity.Festival;
import com.pickstage.backend.entity.InterestArtist;
import com.pickstage.backend.entity.Post;
import com.pickstage.backend.entity.PostLike;
import com.pickstage.backend.entity.Report;
import com.pickstage.backend.entity.User;
import com.pickstage.backend.entity.Venue;
import com.pickstage.backend.entity.VenueReview;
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

// 관리자가 회원 한 명이 남긴 글·댓글·후기·찜·신고를 시간순으로 본다.
// 새로 기록하는 것은 없고 이미 저장된 데이터만 읽는다. 회원이 삭제한 글·댓글·후기는 내용을 보여주지 않는다.
@Service
public class AdminUserActivityService {

    private static final int PREVIEW_LENGTH = 80;
    private static final Pattern MARKDOWN_IMAGE = Pattern.compile("!\\[[^\\]]*\\]\\([^)\\s]*\\)");
    private static final Map<Report.Status, String> STATUS_LABELS = Map.of(
            Report.Status.PENDING, "처리 전",
            Report.Status.DELETED, "삭제 처리",
            Report.Status.DISMISSED, "문제 없음");

    private final UserRepository userRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final VenueReviewRepository venueReviewRepository;
    private final BookmarkRepository bookmarkRepository;
    private final InterestArtistRepository interestArtistRepository;
    private final PostLikeRepository postLikeRepository;
    private final ReportRepository reportRepository;
    private final FestivalRepository festivalRepository;
    private final ArtistRepository artistRepository;
    private final VenueRepository venueRepository;

    public AdminUserActivityService(UserRepository userRepository, PostRepository postRepository,
            CommentRepository commentRepository, VenueReviewRepository venueReviewRepository,
            BookmarkRepository bookmarkRepository, InterestArtistRepository interestArtistRepository,
            PostLikeRepository postLikeRepository, ReportRepository reportRepository,
            FestivalRepository festivalRepository, ArtistRepository artistRepository,
            VenueRepository venueRepository) {
        this.userRepository = userRepository;
        this.postRepository = postRepository;
        this.commentRepository = commentRepository;
        this.venueReviewRepository = venueReviewRepository;
        this.bookmarkRepository = bookmarkRepository;
        this.interestArtistRepository = interestArtistRepository;
        this.postLikeRepository = postLikeRepository;
        this.reportRepository = reportRepository;
        this.festivalRepository = festivalRepository;
        this.artistRepository = artistRepository;
        this.venueRepository = venueRepository;
    }

    @Transactional(readOnly = true)
    public AdminUserActivityResponse getActivity(Long adminId, Long userId) {
        requireAdmin(adminId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("사용자를 찾을 수 없습니다."));

        List<Post> posts = postRepository.findTop100ByUserIdOrderByCreatedAtDesc(userId);
        List<Comment> comments = commentRepository.findTop100ByUserIdOrderByCreatedAtDesc(userId);
        List<VenueReview> reviews = venueReviewRepository.findTop100ByUserIdOrderByCreatedAtDesc(userId);
        List<Bookmark> bookmarks = bookmarkRepository.findTop100ByUserIdOrderByCreatedAtDesc(userId);
        List<InterestArtist> artists = interestArtistRepository.findTop100ByUserIdOrderByCreatedAtDesc(userId);
        List<PostLike> likes = postLikeRepository.findTop100ByUserIdOrderByCreatedAtDesc(userId);
        List<Report> reports = reportRepository.findTop100ByReporterIdOrderByCreatedAtDesc(userId);
        List<Report> received = receivedReports(userId);

        // 댓글·좋아요가 달린 글, 찜한 공연 같은 이름은 한 번에 읽는다
        List<Long> postIds = new ArrayList<>(comments.stream().map(Comment::getPostId).toList());
        likes.forEach(like -> postIds.add(like.getPostId()));
        Map<Long, Post> otherPosts = byId(postRepository.findAllById(postIds), Post::getId);
        Map<Long, Festival> festivals = byId(festivalRepository
                .findAllById(bookmarks.stream().map(Bookmark::getFestivalId).toList()), Festival::getId);
        Map<Long, Artist> artistNames = byId(artistRepository
                .findAllById(artists.stream().map(InterestArtist::getArtistId).toList()), Artist::getId);
        Map<Long, Venue> venues = byId(venueRepository
                .findAllById(reviews.stream().map(VenueReview::getVenueId).toList()), Venue::getId);

        List<Item> items = new ArrayList<>();
        for (Post post : posts) {
            boolean deleted = post.getDeletedAt() != null;
            items.add(new Item("post", post.getCreatedAt(),
                    deleted ? "삭제한 글" : post.getTitle(),
                    deleted ? null : preview(post.getContent()),
                    deleted ? null : "/community/" + post.getId(),
                    state(post.getDeletedAt(), post.getHiddenAt())));
        }
        for (Comment comment : comments) {
            boolean deleted = comment.getDeletedAt() != null;
            items.add(new Item("comment", comment.getCreatedAt(),
                    "'" + postTitle(otherPosts.get(comment.getPostId())) + "' 글에 댓글",
                    deleted ? null : preview(comment.getContent()),
                    postLink(otherPosts.get(comment.getPostId())),
                    state(comment.getDeletedAt(), comment.getHiddenAt())));
        }
        for (VenueReview review : reviews) {
            boolean deleted = review.getDeletedAt() != null;
            Venue venue = venues.get(review.getVenueId());
            items.add(new Item("review", review.getCreatedAt(),
                    (venue == null ? "없는 공연장" : venue.getName()) + " ★" + review.getRating(),
                    deleted ? null : preview(review.getContent()),
                    venue == null ? null : "/venues/" + venue.getId(),
                    state(review.getDeletedAt(), review.getHiddenAt())));
        }
        for (Bookmark bookmark : bookmarks) {
            Festival festival = festivals.get(bookmark.getFestivalId());
            items.add(new Item("bookmark", bookmark.getCreatedAt(),
                    festival == null ? "없는 공연" : festival.getTitle(), null,
                    festival == null ? null : "/performances/" + festival.getId(), null));
        }
        for (InterestArtist interest : artists) {
            Artist artist = artistNames.get(interest.getArtistId());
            items.add(new Item("artist", interest.getCreatedAt(),
                    artist == null ? "없는 아티스트" : artist.getName(), null,
                    artist == null ? null : "/artists/" + artist.getId(), null));
        }
        for (PostLike like : likes) {
            Post post = otherPosts.get(like.getPostId());
            items.add(new Item("like", like.getCreatedAt(), postTitle(post), null, postLink(post), null));
        }
        for (Report report : reports) {
            items.add(reportItem("report", report, "신고함"));
        }
        for (Report report : received) {
            items.add(reportItem("reported", report, "신고받음"));
        }
        items.sort(Comparator.comparing(Item::at, Comparator.nullsLast(Comparator.reverseOrder())));

        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("post", postRepository.countByUserId(userId));
        counts.put("comment", commentRepository.countByUserId(userId));
        counts.put("review", venueReviewRepository.countByUserId(userId));
        counts.put("bookmark", bookmarkRepository.countByUserId(userId));
        counts.put("artist", interestArtistRepository.countByUserId(userId));
        counts.put("like", postLikeRepository.countByUserId(userId));
        counts.put("report", reportRepository.countByReporterId(userId));
        counts.put("reported", (long) received.size());

        Member member = new Member(user.getId(), user.getEmail(), user.getNickname(), user.getRole().name(),
                user.getCreatedAt(), user.getDeletedAt() != null, user.getBannedAt() != null);
        return new AdminUserActivityResponse(member, counts, items);
    }

    // 이 회원 자체, 또는 이 회원이 쓴 글·댓글·후기에 들어온 신고
    private List<Report> receivedReports(Long userId) {
        List<Report> result = new ArrayList<>();
        addReports(result, Report.TargetType.USER, List.of(userId));
        addReports(result, Report.TargetType.POST, postRepository.findIdsByUserId(userId));
        addReports(result, Report.TargetType.COMMENT, commentRepository.findIdsByUserId(userId));
        addReports(result, Report.TargetType.VENUE_REVIEW, venueReviewRepository.findIdsByUserId(userId));
        return result;
    }

    private void addReports(List<Report> result, Report.TargetType type, Collection<Long> targetIds) {
        if (!targetIds.isEmpty()) {
            result.addAll(reportRepository.findByTargetTypeAndTargetIdIn(type, targetIds));
        }
    }

    private Item reportItem(String type, Report report, String verb) {
        String title = ReportNotifier.TARGET_LABELS.get(report.getTargetType()) + " " + verb + " ("
                + ReportNotifier.REASON_LABELS.get(report.getReason()) + ")";
        String link = switch (report.getTargetType()) {
            case POST -> "/community/" + report.getTargetId();
            case USER -> "/users/" + report.getTargetId();
            default -> null;
        };
        return new Item(type, report.getCreatedAt(), title, report.getDetail(), link,
                STATUS_LABELS.get(report.getStatus()));
    }

    private static <T> Map<Long, T> byId(Iterable<T> rows, Function<T, Long> id) {
        List<T> list = new ArrayList<>();
        rows.forEach(list::add);
        return list.stream().collect(Collectors.toMap(id, Function.identity(), (first, second) -> first));
    }

    private static String postTitle(Post post) {
        return post == null || post.getDeletedAt() != null ? "삭제된 글" : post.getTitle();
    }

    private static String postLink(Post post) {
        return post == null || post.getDeletedAt() != null ? null : "/community/" + post.getId();
    }

    private static String state(LocalDateTime deletedAt, LocalDateTime hiddenAt) {
        if (deletedAt != null) {
            return "삭제함";
        }
        return hiddenAt != null ? "숨김" : null;
    }

    private static String preview(String content) {
        if (content == null) {
            return null;
        }
        String text = MARKDOWN_IMAGE.matcher(content).replaceAll("[사진]").replaceAll("\\s+", " ").trim();
        return text.length() > PREVIEW_LENGTH ? text.substring(0, PREVIEW_LENGTH) + "…" : text;
    }

    private void requireAdmin(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("사용자를 찾을 수 없습니다."));
        if (user.getRole() != User.Role.admin) {
            throw new AccessDeniedException("관리자 권한이 없습니다.");
        }
    }
}
