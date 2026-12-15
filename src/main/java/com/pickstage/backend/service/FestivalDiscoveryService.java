package com.pickstage.backend.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pickstage.backend.dto.FestivalCandidateDraftResponse;
import com.pickstage.backend.entity.Festival;
import com.pickstage.backend.entity.FestivalCandidate;
import com.pickstage.backend.entity.FestivalCandidate.Status;
import com.pickstage.backend.entity.User;
import com.pickstage.backend.repository.ArtistRepository;
import com.pickstage.backend.repository.FestivalCandidateRepository;
import com.pickstage.backend.repository.FestivalRepository;
import com.pickstage.backend.repository.FestivalTicketRepository;
import com.pickstage.backend.repository.UserRepository;

// 우리 사이트에 없는 새 공연을 KOPIS에서 찾아 후보로 쌓는다. 바로 등록하지 않는다.
// 대중음악 공연이 너무 많아서, 축제이거나 우리 DB의 아티스트가 나오는 것만 남기고,
// 재즈·트로트 같은 다루지 않는 장르와 이미 있는 공연과 같은 날 같은 공연장인 공연은 뺀다.
@Service
public class FestivalDiscoveryService {

    private static final Logger log = LoggerFactory.getLogger(FestivalDiscoveryService.class);
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final int DAYS_AHEAD = 180;
    // 최근 이만큼 사이에 KOPIS에 등록·수정된 공연만 본다
    private static final int CHANGED_WITHIN_DAYS = 30;
    // 상세 조회가 계속 실패하면 그만둔다
    private static final int MAX_CONSECUTIVE_FAILURES = 10;
    private static final int MAX_ARTIST_TEXT = 500;

    private final KopisPerformanceService kopis;
    private final FestivalCandidateRepository candidateRepository;
    private final FestivalRepository festivalRepository;
    private final FestivalTicketRepository festivalTicketRepository;
    private final ArtistRepository artistRepository;
    private final ArtistMatchService artistMatchService;
    private final FestivalDraftService draftService;
    private final UserRepository userRepository;
    private final long pauseMillis;
    // 조건에 안 맞아 넘긴 공연 (서버가 재시작되면 지워지고 다시 확인한다)
    private final Set<String> skipped = ConcurrentHashMap.newKeySet();

    public record Result(List<FestivalCandidate> added, int failed) {
    }

    @Autowired
    public FestivalDiscoveryService(KopisPerformanceService kopis, FestivalCandidateRepository candidateRepository,
            FestivalRepository festivalRepository, FestivalTicketRepository festivalTicketRepository,
            ArtistRepository artistRepository, ArtistMatchService artistMatchService, FestivalDraftService draftService,
            UserRepository userRepository) {
        this(kopis, candidateRepository, festivalRepository, festivalTicketRepository, artistRepository,
                artistMatchService, draftService, userRepository, 150);
    }

    // 테스트에서 쉬지 않도록 바꿀 때 쓴다
    FestivalDiscoveryService(KopisPerformanceService kopis, FestivalCandidateRepository candidateRepository,
            FestivalRepository festivalRepository, FestivalTicketRepository festivalTicketRepository,
            ArtistRepository artistRepository, ArtistMatchService artistMatchService, FestivalDraftService draftService,
            UserRepository userRepository, long pauseMillis) {
        this.kopis = kopis;
        this.candidateRepository = candidateRepository;
        this.festivalRepository = festivalRepository;
        this.festivalTicketRepository = festivalTicketRepository;
        this.artistRepository = artistRepository;
        this.artistMatchService = artistMatchService;
        this.draftService = draftService;
        this.userRepository = userRepository;
        this.pauseMillis = pauseMillis;
    }

    // 새 후보를 찾아 저장한다. 목록 조회가 실패하면 예외를 던진다.
    public Result discover() throws Exception {
        LocalDate today = LocalDate.now(KOREA);
        List<KopisPerformanceService.Summary> listed =
                kopis.listPopularMusic(today, today.plusDays(DAYS_AHEAD), today.minusDays(CHANGED_WITHIN_DAYS));

        Set<String> known = new HashSet<>(candidateRepository.findAllKopisIds());
        List<Festival> festivals = festivalRepository.findByEndDateGreaterThanEqual(today);
        List<KopisPerformanceService.Summary> ours = summaries(festivals);
        Set<String> bookingUrls = bookingUrls(festivals);
        var artists = artistRepository.findAll();

        List<FestivalCandidate> pending = new ArrayList<>(candidateRepository.findByStatusOrderByStartDateAsc(Status.PENDING));
        List<FestivalCandidate> added = new ArrayList<>();
        int failed = 0;
        int consecutive = 0;
        for (KopisPerformanceService.Summary show : listed) {
            if (show.start() == null || show.end() == null || show.end().isBefore(today)
                    || known.contains(show.id()) || skipped.contains(show.id())) {
                continue;
            }
            if (KopisPerformanceService.pickMatch(show.title(), show.start(), show.end(), ours).isPresent()) {
                continue;
            }
            if (!DiscoveryScope.isInScope(show.title(), null)) {
                skipped.add(show.id());
                continue;
            }
            // 같은 날 같은 공연장에 이미 우리 공연이 있으면 같은 공연이다
            if (ours.stream().anyMatch(f -> DiscoveryScope.sameSlot(show.start(), show.end(), show.venueName(),
                    f.start(), f.end(), f.venueName()))) {
                skipped.add(show.id());
                continue;
            }
            // 이미 후보로 올라 있는 공연과 같은 날 같은 공연장이면 또 올리지 않는다
            if (pending.stream().anyMatch(c -> DiscoveryScope.sameSlot(show.start(), show.end(), show.venueName(),
                    c.getStartDate(), c.getEndDate(), c.getVenueName()))) {
                continue;
            }
            try {
                pause();
                var detail = kopis.detail(show.id()).orElse(null);
                consecutive = 0;
                if (detail == null) {
                    continue;
                }
                if (detail.performance().vendors().stream().anyMatch(v -> bookingUrls.contains(v.url()))) {
                    skipped.add(show.id());
                    continue;
                }
                if (!DiscoveryScope.isInScope(detail.performance().title(), detail.performance().cast())) {
                    skipped.add(show.id());
                    continue;
                }
                Set<String> matched = new LinkedHashSet<>();
                detail.performance().cast()
                        .forEach(name -> artistMatchService.find(name).ifPresent(artist -> matched.add(artist.getName())));
                matched.addAll(ArtistTitleMatcher.artistsIn(show.title(), artists));
                if (!detail.festival() && matched.isEmpty()) {
                    skipped.add(show.id());
                    continue;
                }
                FestivalCandidate saved = candidateRepository.save(candidate(show, detail, matched));
                added.add(saved);
                pending.add(saved);
            } catch (Exception e) {
                // 예외 메시지에는 인증키가 담긴 주소가 들어갈 수 있어 남기지 않는다
                log.warn("KOPIS 공연 {} 확인에 실패했어요: {}", show.id(), e.getClass().getSimpleName());
                failed++;
                if (++consecutive >= MAX_CONSECUTIVE_FAILURES) {
                    break;
                }
            }
        }
        log.info("새 공연 찾기: KOPIS {}건 중 새 후보 {}건, 실패 {}건", listed.size(), added.size(), failed);
        return new Result(added, failed);
    }

    // 확인 대기 목록. 이미 끝났거나 그사이에 직접 등록한 공연은 뺀다.
    public List<FestivalCandidate> getPending(Long adminId) {
        requireAdmin(adminId);
        LocalDate today = LocalDate.now(KOREA);
        List<KopisPerformanceService.Summary> ours = summaries(festivalRepository.findByEndDateGreaterThanEqual(today));
        List<FestivalCandidate> shown = new ArrayList<>();
        candidateRepository.findByStatusOrderByStartDateAsc(Status.PENDING).stream()
                .filter(c -> !c.getEndDate().isBefore(today))
                .filter(c -> DiscoveryScope.isInScope(c.getTitle(), null))
                .filter(c -> KopisPerformanceService.pickMatch(c.getTitle(), c.getStartDate(), c.getEndDate(), ours).isEmpty())
                .filter(c -> ours.stream().noneMatch(f -> DiscoveryScope.sameSlot(c.getStartDate(), c.getEndDate(),
                        c.getVenueName(), f.start(), f.end(), f.venueName())))
                .forEach(c -> addOrReplaceDuplicate(shown, c));
        return shown;
    }

    // 같은 날 같은 공연장의 후보가 여러 개면 하나만 보여준다. 축제 표시가 있거나 아티스트가 더 많은 쪽을 남긴다.
    private static void addOrReplaceDuplicate(List<FestivalCandidate> shown, FestivalCandidate next) {
        for (int i = 0; i < shown.size(); i++) {
            FestivalCandidate kept = shown.get(i);
            if (DiscoveryScope.sameSlot(next.getStartDate(), next.getEndDate(), next.getVenueName(),
                    kept.getStartDate(), kept.getEndDate(), kept.getVenueName())) {
                if (weight(next) > weight(kept)) {
                    shown.set(i, next);
                }
                return;
            }
        }
        shown.add(next);
    }

    private static int weight(FestivalCandidate candidate) {
        String artists = candidate.getMatchedArtists();
        int count = artists == null || artists.isBlank() ? 0 : artists.split(", ").length;
        return (candidate.isFestival() ? 100 : 0) + count;
    }

    // 등록 폼을 채울 초안. KOPIS에서 최신 정보를 다시 읽는다.
    public FestivalCandidateDraftResponse getDraft(Long adminId, Long candidateId) {
        requireAdmin(adminId);
        FestivalCandidate candidate = find(candidateId);
        KopisPerformanceService.Detail detail;
        try {
            detail = kopis.detail(candidate.getKopisId()).orElse(null);
        } catch (Exception e) {
            log.warn("KOPIS 공연 {} 상세 조회에 실패했어요: {}", candidate.getKopisId(), e.getClass().getSimpleName());
            detail = null;
        }
        if (detail == null || detail.start() == null) {
            throw new IllegalStateException("KOPIS에서 공연 정보를 가져오지 못했어요. 잠시 후 다시 시도해 주세요.");
        }
        List<String> inTitle = ArtistTitleMatcher.artistsIn(detail.performance().title(), artistRepository.findAll());
        return new FestivalCandidateDraftResponse(candidate.getId(), detail.posterUrl(),
                draftService.createDraftFromKopis(detail, FestivalUpdateScanner.toTickets(detail.performance()), inTitle));
    }

    @Transactional
    public void markRegistered(Long adminId, Long candidateId) {
        requireAdmin(adminId);
        find(candidateId).handle(Status.REGISTERED, adminId);
    }

    @Transactional
    public void dismiss(Long adminId, Long candidateId) {
        requireAdmin(adminId);
        find(candidateId).handle(Status.DISMISSED, adminId);
    }

    private FestivalCandidate candidate(KopisPerformanceService.Summary show, KopisPerformanceService.Detail detail,
            Set<String> matched) {
        String artists = String.join(", ", matched);
        String venue = show.venueName();
        return FestivalCandidate.builder()
                .kopisId(show.id())
                .title(cut(show.title(), 255))
                .startDate(show.start())
                .endDate(show.end())
                .venueName(cut(venue, 255))
                .area(cut(detail.area(), 50))
                .posterUrl(cut(detail.posterUrl(), 500))
                .festival(detail.festival())
                .matchedArtists(artists.isEmpty() ? null : cut(artists, MAX_ARTIST_TEXT))
                .status(Status.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
    }

    private static List<KopisPerformanceService.Summary> summaries(List<Festival> festivals) {
        return festivals.stream()
                .filter(f -> f.getStartDate() != null && f.getEndDate() != null)
                .map(f -> new KopisPerformanceService.Summary(String.valueOf(f.getId()), f.getTitle(), f.getStartDate(),
                        f.getEndDate(), f.getVenueName()))
                .toList();
    }

    private Set<String> bookingUrls(List<Festival> festivals) {
        Set<String> urls = new HashSet<>();
        for (Festival festival : festivals) {
            urls.add(festival.getBookingUrl());
            festivalTicketRepository.findByFestivalIdOrderBySortOrderAsc(festival.getId())
                    .forEach(ticket -> urls.add(ticket.getBookingUrl()));
        }
        urls.removeIf(url -> url == null || url.isBlank());
        return urls;
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private void pause() throws InterruptedException {
        if (pauseMillis > 0) {
            Thread.sleep(pauseMillis);
        }
    }

    private FestivalCandidate find(Long id) {
        return candidateRepository.findById(id)
                .orElseThrow(() -> new IllegalStateException("존재하지 않는 공연 후보입니다."));
    }

    private void requireAdmin(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("사용자를 찾을 수 없습니다."));
        if (!user.getRole().equals(User.Role.admin)) {
            throw new AccessDeniedException("관리자 권한이 없습니다.");
        }
    }
}
