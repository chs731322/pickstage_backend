package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import com.pickstage.backend.entity.Artist;
import com.pickstage.backend.entity.Festival;
import com.pickstage.backend.entity.FestivalCandidate;
import com.pickstage.backend.entity.User;
import com.pickstage.backend.repository.ArtistRepository;
import com.pickstage.backend.repository.FestivalCandidateRepository;
import com.pickstage.backend.repository.FestivalRepository;
import com.pickstage.backend.repository.FestivalTicketRepository;
import com.pickstage.backend.repository.UserRepository;

class FestivalDiscoveryServiceTest {

    private final LocalDate day = LocalDate.now().plusDays(20);
    private KopisPerformanceService kopis;
    private FestivalCandidateRepository candidates;
    private FestivalRepository festivals;
    private ArtistRepository artists;
    private UserRepository users;
    private FestivalDiscoveryService service;

    @BeforeEach
    void setUp() throws Exception {
        kopis = mock(KopisPerformanceService.class);
        candidates = mock(FestivalCandidateRepository.class);
        festivals = mock(FestivalRepository.class);
        artists = mock(ArtistRepository.class);
        users = mock(UserRepository.class);
        service = new FestivalDiscoveryService(kopis, candidates, festivals, mock(FestivalTicketRepository.class), artists,
                mock(ArtistMatchService.class), mock(FestivalDraftService.class), users, 0);

        when(candidates.save(any())).thenAnswer(call -> call.getArgument(0));
        when(candidates.findAllKopisIds()).thenReturn(List.of("PF_KNOWN"));
        when(festivals.findByEndDateGreaterThanEqual(any())).thenReturn(List.of(Festival.builder().id(1L)
                .title("이미 있는 페스티벌").startDate(day).endDate(day).venueName("롤링홀")
                .bookingUrl("https://ticket.example/1").build()));
        when(artists.findAll()).thenReturn(List.of(Artist.builder().id(5L).name("데이브레이크").build()));
    }

    private KopisPerformanceService.Summary show(String id, String title) {
        return showAt(id, title, "예스24라이브홀 (예스24라이브홀)");
    }

    private KopisPerformanceService.Summary showAt(String id, String title, String venue) {
        return new KopisPerformanceService.Summary(id, title, day, day, venue);
    }

    private void listed(KopisPerformanceService.Summary... shows) throws Exception {
        when(kopis.listPopularMusic(any(), any(), any())).thenReturn(List.of(shows));
    }

    private void detail(String id, boolean festival, String bookingUrl) throws Exception {
        List<KopisPerformanceService.Vendor> vendors = bookingUrl == null ? List.of()
                : List.of(new KopisPerformanceService.Vendor("예매처", bookingUrl));
        when(kopis.detail(id)).thenReturn(Optional.of(new KopisPerformanceService.Detail(
                new KopisPerformanceService.Performance(id, id, List.of(), List.of(), vendors), day, day,
                "롤링홀 (롤링홀)", "서울특별시", "https://poster", festival)));
    }

    @Test
    void 축제이거나_우리_아티스트가_나오는_새_공연만_후보로_올린다() throws Exception {
        listed(show("PF_FEST", "겨울 음악 축제"), showAt("PF_ARTIST", "데이브레이크 연말 콘서트", "블루스퀘어 (마스터카드홀)"),
                show("PF_OTHER", "동네 작은 공연"));
        detail("PF_FEST", true, null);
        detail("PF_ARTIST", false, null);
        detail("PF_OTHER", false, null);

        var result = service.discover();

        assertEquals(List.of("PF_FEST", "PF_ARTIST"), result.added().stream().map(FestivalCandidate::getKopisId).toList());
        assertEquals("데이브레이크", result.added().get(1).getMatchedArtists());
    }

    @Test
    void 같은_날_같은_공연장에_이미_있는_공연은_후보로_올리지_않는다() throws Exception {
        listed(showAt("PF_DUP", "제목이 다른 같은 공연", "롤링홀 (롤링홀)"), show("PF_FEST", "겨울 음악 축제"));
        detail("PF_FEST", true, null);

        var result = service.discover();

        assertEquals(List.of("PF_FEST"), result.added().stream().map(FestivalCandidate::getKopisId).toList());
        verify(kopis, never()).detail("PF_DUP");
    }

    @Test
    void 이번에_찾은_공연끼리도_같은_날_같은_공연장이면_하나만_올린다() throws Exception {
        listed(show("PF_A", "겨울 음악 축제"), show("PF_B", "겨울 음악 축제 (재공연 아님)"));
        detail("PF_A", true, null);
        detail("PF_B", true, null);

        var result = service.discover();

        assertEquals(List.of("PF_A"), result.added().stream().map(FestivalCandidate::getKopisId).toList());
    }

    @Test
    void 재즈와_트로트_같은_장르는_후보로_올리지_않는다() throws Exception {
        listed(showAt("PF_JAZZ", "서울 재즈 페스티벌", "에이홀 공연장"), showAt("PF_TROT", "전국 트로트 페스티벌", "비홀 공연장"),
                showAt("PF_CAST", "가을 음악 축제", "씨홀 공연장"), showAt("PF_OK", "인디 락 페스티벌", "디홀 공연장"));
        detail("PF_CAST", true, null);
        when(kopis.detail("PF_CAST")).thenReturn(Optional.of(new KopisPerformanceService.Detail(
                new KopisPerformanceService.Performance("PF_CAST", "가을 음악 축제", List.of("서울시립 오케스트라"), List.of(), List.of()),
                day, day, "씨홀 공연장", "서울특별시", "https://poster", true)));
        detail("PF_OK", true, null);

        var result = service.discover();

        assertEquals(List.of("PF_OK"), result.added().stream().map(FestivalCandidate::getKopisId).toList());
        verify(kopis, never()).detail("PF_JAZZ");
        verify(kopis, never()).detail("PF_TROT");
    }

    @Test
    void 확인_대기_목록에서도_재즈와_같은_날_같은_공연장_중복은_뺀다() {
        when(users.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).role(User.Role.admin).build()));
        when(candidates.findByStatusOrderByStartDateAsc(any())).thenReturn(List.of(
                FestivalCandidate.builder().id(1L).kopisId("A").title("재즈 나이트").startDate(day).endDate(day).venueName("에이홀 공연장").build(),
                FestivalCandidate.builder().id(2L).kopisId("B").title("록 공연").startDate(day).endDate(day).venueName("비홀 공연장")
                        .matchedArtists("데이브레이크").build(),
                FestivalCandidate.builder().id(3L).kopisId("C").title("록 공연 2").startDate(day).endDate(day).venueName("비홀 공연장")
                        .festival(true).build(),
                FestivalCandidate.builder().id(4L).kopisId("D").title("다른 공연").startDate(day).endDate(day).venueName("롤링홀")
                        .festival(true).build()));

        var shown = service.getPending(1L);

        // 재즈는 빼고, B홀의 두 공연 중 축제 표시가 있는 쪽만, 롤링홀은 이미 우리 공연이 있어서 뺀다
        assertEquals(List.of(3L), shown.stream().map(FestivalCandidate::getId).toList());
    }

    @Test
    void 이미_있거나_올렸던_공연은_다시_올리지_않는다() throws Exception {
        listed(show("PF_SAME", "이미 있는 페스티벌 [서울]"), show("PF_KNOWN", "올렸던 공연"), show("PF_LINK", "예매 링크가 같은 공연"));
        detail("PF_LINK", true, "https://ticket.example/1");

        assertTrue(service.discover().added().isEmpty());
        verify(kopis, never()).detail("PF_SAME");
        verify(kopis, never()).detail("PF_KNOWN");
        verify(candidates, never()).save(any());
    }

    @Test
    void 상세_조회가_하나_실패해도_나머지는_계속한다() throws Exception {
        listed(show("PF_BAD", "실패하는 공연"), show("PF_FEST", "겨울 음악 축제"));
        when(kopis.detail("PF_BAD")).thenThrow(new IllegalStateException("boom"));
        detail("PF_FEST", true, null);

        var result = service.discover();

        assertEquals(1, result.added().size());
        assertEquals(1, result.failed());
    }

    @Test
    void 관리자가_아니면_목록을_볼_수_없다() {
        when(users.findById(2L)).thenReturn(Optional.of(User.builder().id(2L).role(User.Role.user).build()));
        assertThrows(AccessDeniedException.class, () -> service.getPending(2L));
    }
}
