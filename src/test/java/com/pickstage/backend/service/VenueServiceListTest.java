package com.pickstage.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;

import com.pickstage.backend.dto.VenueListResponse;
import com.pickstage.backend.entity.Festival;
import com.pickstage.backend.entity.Venue;
import com.pickstage.backend.repository.FestivalRepository;
import com.pickstage.backend.repository.ReviewImageRepository;
import com.pickstage.backend.repository.UserRepository;
import com.pickstage.backend.repository.VenueImageRepository;
import com.pickstage.backend.repository.VenueRepository;
import com.pickstage.backend.repository.VenueReviewRepository;

class VenueServiceListTest {

    private final VenueRepository venueRepository = mock(VenueRepository.class);
    private final VenueImageRepository venueImageRepository = mock(VenueImageRepository.class);
    private final FestivalRepository festivalRepository = mock(FestivalRepository.class);
    private final VenueService service = new VenueService(venueRepository, venueImageRepository, festivalRepository,
            mock(VenueReviewRepository.class), mock(UserRepository.class), mock(ReviewImageRepository.class),
            mock(BlockService.class));

    private final Venue hall = Venue.builder().id(1L).name("롤링홀").build();
    private final Venue empty = Venue.builder().id(2L).name("빈 공연장").build();

    private static Festival show(String title, Venue venue, String venueName, String start, String poster) {
        return Festival.builder().title(title).venue(venue).venueName(venueName)
                .startDate(LocalDate.parse(start)).endDate(LocalDate.parse(start)).posterUrl(poster).build();
    }

    @Test
    void 예정_공연_수와_가까운_공연_포스터를_함께_준다() {
        when(venueRepository.findByFiltersOrderByFestivalCountDesc(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(hall, empty)));
        when(venueImageRepository.findFirstByVenueIdOrderBySortOrderAsc(any())).thenReturn(Optional.empty());
        Venue other = Venue.builder().id(9L).name("다른 곳").build();
        when(festivalRepository.findByEndDateGreaterThanEqual(any())).thenReturn(List.of(
                show("넷째", hall, "롤링홀", "2027-03-04", "d.jpg"),
                show("첫째", hall, "롤링홀", "2027-03-01", null),
                show("이름만 같은 둘째", null, "롤링홀", "2027-03-02", "b.jpg"),
                show("셋째", hall, "Rolling Hall", "2027-03-03", "c.jpg"),
                show("다섯째", hall, "롤링홀", "2027-03-05", "e.jpg"),
                show("다른 공연장", other, "롤링홀", "2027-03-01", "x.jpg")));

        List<VenueListResponse> result = service.getVenues(null, null, null, 0, 20).getContent();

        assertThat(result.get(0).getUpcomingCount()).isEqualTo(5);
        assertThat(result.get(0).getNextTitle()).isEqualTo("첫째");
        assertThat(result.get(0).getNextStartDate()).isEqualTo(LocalDate.parse("2027-03-01"));
        assertThat(result.get(0).getPosters()).containsExactly("b.jpg", "c.jpg", "d.jpg");
        assertThat(result.get(1).getUpcomingCount()).isZero();
        assertThat(result.get(1).getNextTitle()).isNull();
        assertThat(result.get(1).getPosters()).isEmpty();
    }
}
