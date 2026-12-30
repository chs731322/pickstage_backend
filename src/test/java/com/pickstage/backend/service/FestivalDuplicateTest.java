package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.pickstage.backend.dto.AdminFestivalRequest;
import com.pickstage.backend.entity.Festival;
import com.pickstage.backend.entity.User;
import com.pickstage.backend.entity.Venue;
import com.pickstage.backend.global.exception.DuplicateRequestException;
import com.pickstage.backend.repository.BookmarkRepository;
import com.pickstage.backend.repository.FestivalArtistRepository;
import com.pickstage.backend.repository.FestivalImageRepository;
import com.pickstage.backend.repository.FestivalRepository;
import com.pickstage.backend.repository.FestivalTicketRepository;
import com.pickstage.backend.repository.NotificationRepository;
import com.pickstage.backend.repository.PostRepository;
import com.pickstage.backend.repository.UserRepository;
import com.pickstage.backend.repository.VenueRepository;

class FestivalDuplicateTest {

    private static final String TITLE = "나의 정원";

    private final FestivalRepository festivalRepository = mock(FestivalRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final VenueRepository venueRepository = mock(VenueRepository.class);
    private final FestivalService service = new FestivalService(festivalRepository,
            mock(FestivalImageRepository.class), mock(FestivalArtistRepository.class),
            mock(FestivalTicketRepository.class), userRepository, venueRepository, mock(BookmarkRepository.class),
            mock(NotificationRepository.class), mock(PostRepository.class), mock(ArtistMatchService.class),
            mock(KopisVenueService.class), mock(ViewGuard.class));

    @BeforeEach
    void existing() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).role(User.Role.admin).build()));
        Venue seoul = venue(10L, "명화라이브홀");
        when(venueRepository.findById(10L)).thenReturn(Optional.of(seoul));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue(20L, "소향씨어터")));
        when(festivalRepository.findByTitle(TITLE)).thenReturn(List.of(Festival.builder()
                .id(1284L).title(TITLE).venue(seoul).venueName("명화라이브홀").startDate(LocalDate.of(2026, 12, 20))
                .build()));
        when(festivalRepository.save(any(Festival.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void 같은_제목_같은_날_같은_공연장은_거절한다() {
        assertThrows(DuplicateRequestException.class,
                () -> service.createFestival(1L, request(10L, LocalDate.of(2026, 12, 20))));
    }

    @Test
    void 투어의_다른_도시_공연은_제목이_같아도_등록한다() {
        assertDoesNotThrow(() -> service.createFestival(1L, request(20L, LocalDate.of(2027, 1, 9))));
    }

    @Test
    void 같은_공연장이라도_날짜가_다르면_등록한다() {
        assertDoesNotThrow(() -> service.createFestival(1L, request(10L, LocalDate.of(2027, 1, 9))));
    }

    private static Venue venue(Long id, String name) {
        return Venue.builder().id(id).name(name).build();
    }

    private static AdminFestivalRequest request(Long venueId, LocalDate start) {
        AdminFestivalRequest request = mock(AdminFestivalRequest.class);
        when(request.getTitle()).thenReturn(TITLE);
        when(request.getVenueId()).thenReturn(venueId);
        when(request.getStartDate()).thenReturn(start);
        when(request.getEndDate()).thenReturn(start);
        return request;
    }
}
