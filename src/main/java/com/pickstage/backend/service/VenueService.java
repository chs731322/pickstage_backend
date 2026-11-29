package com.pickstage.backend.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import com.pickstage.backend.repository.VenueRepository;
import com.pickstage.backend.repository.VenueImageRepository;
import com.pickstage.backend.repository.UserRepository;
import com.pickstage.backend.dto.PageResponse;
import com.pickstage.backend.dto.VenueDetailResponse;
import com.pickstage.backend.dto.VenueImageInfo;
import com.pickstage.backend.dto.VenueListResponse;
import com.pickstage.backend.dto.VenueReviewInfo;
import com.pickstage.backend.dto.VenueUpcomingConcertInfo;
import com.pickstage.backend.entity.Festival;
import com.pickstage.backend.entity.Venue;
import com.pickstage.backend.repository.FestivalRepository;
import com.pickstage.backend.repository.VenueReviewRepository;
import com.pickstage.backend.repository.ReviewImageRepository;
import com.pickstage.backend.entity.ReviewImage;

@Service
public class VenueService {
    /*
     * 1. venueRepository.findById(id) → 없으면
     * IllegalStateException("존재하지 않는 공연장입니다.") (404)
     * 2. venueImageRepository.findByVenueIdOrderBySortOrderAsc(id) →
     * VenueImageInfo로 변환
     * 3. festivalRepository.findByVenueIdAndStartDateGreaterThanEqual(id,
     * LocalDate.now()) → 작은 DTO로 변환
     * 4. venueReviewRepository.findByVenueIdAndDeletedAtIsNullAndHiddenAtIsNull(id) →
     * VenueReviewInfo로 변환 (userRepository로 닉네임 조회)
     * 5. 넷 다 합쳐서 VenueDetailResponse 빌드
     */

    private final VenueRepository venueRepository;
    private final VenueImageRepository venueImageRepository;
    private final FestivalRepository festivalRepository;
    private final VenueReviewRepository venueReviewRepository;
    private final UserRepository userRepository;
    private final ReviewImageRepository reviewImageRepository;
    private final BlockService blockService;

    public VenueService(VenueRepository venueRepository, VenueImageRepository venueImageRepository,
            FestivalRepository festivalRepository, VenueReviewRepository venueReviewRepository,
            UserRepository userRepository, ReviewImageRepository reviewImageRepository,
            BlockService blockService) {
        this.blockService = blockService;
        this.venueRepository = venueRepository;
        this.venueImageRepository = venueImageRepository;
        this.festivalRepository = festivalRepository;
        this.venueReviewRepository = venueReviewRepository;
        this.userRepository = userRepository;
        this.reviewImageRepository = reviewImageRepository;
    }

    // 공연장 목록 조회
    public PageResponse<VenueListResponse> getVenues(
            String region, String keyword, String sort, int page, int size) {

        if (page < 0 || size <= 0) {
            throw new IllegalArgumentException("올바르지 않은 요청입니다.");
        }

        Page<Venue> venues;

        if ("popular".equals(sort)) {
            Pageable pageable = PageRequest.of(page, size);
            venues = venueRepository.findByFiltersOrderByReviewCountDesc(region, keyword, pageable);
        } else {
            // 기본: 공연이 많이 열리는 공연장부터
            Pageable pageable = PageRequest.of(page, size);
            venues = venueRepository.findByFiltersOrderByFestivalCountDesc(region, keyword, today(), pageable);
        }

        // 예정 공연을 한 번에 읽어 두고 공연장별로 나눠 담는다 (공연장마다 다시 묻지 않는다)
        List<Festival> upcoming = festivalRepository.findByEndDateGreaterThanEqual(today());

        Page<VenueListResponse> content = venues.map(venue -> {
            List<Festival> shows = showsAt(venue, upcoming);
            Festival next = shows.isEmpty() ? null : shows.get(0);
            return VenueListResponse.builder()
                    .id(venue.getId())
                    .name(venue.getName())
                    .address(venue.getAddress())
                    .region(venue.getRegion())
                    .image(venueImageRepository.findFirstByVenueIdOrderBySortOrderAsc(venue.getId())
                            .map(image -> image.getImageUrl())
                            .orElse(null))
                    .upcomingCount(shows.size())
                    .nextTitle(next == null ? null : next.getTitle())
                    .nextStartDate(next == null ? null : next.getStartDate())
                    .posters(shows.stream()
                            .map(Festival::getPosterUrl)
                            .filter(url -> url != null && !url.isBlank())
                            .limit(3)
                            .toList())
                    .build();
        });

        return PageResponse.of(content);
    }

    // 이 공연장의 예정 공연, 가까운 날짜부터. 공연장 id가 아직 연결되지 않은 공연은 이름이 같으면 포함한다
    private static List<Festival> showsAt(Venue venue, List<Festival> upcoming) {
        return upcoming.stream()
                .filter(festival -> festival.getVenue() != null
                        ? venue.getId().equals(festival.getVenue().getId())
                        : venue.getName() != null && venue.getName().equals(festival.getVenueName()))
                .sorted(Comparator.comparing(Festival::getStartDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    // 공연장 상세 조회 (로그인했다면, 내가 차단한 사용자의 후기는 뺀다)
    public VenueDetailResponse getVenueDetail(Long id, Long viewerId) {
        var venue = venueRepository.findById(id)
                .orElseThrow(() -> new IllegalStateException("존재하지 않는 공연장입니다."));
        var images = venueImageRepository.findByVenueIdOrderBySortOrderAsc(id).stream()
                .map(image -> VenueImageInfo.builder()
                        .id(image.getId())
                        .imageUrl(image.getImageUrl())
                        .imageType(image.getImageType())
                        .sortOrder(image.getSortOrder())
                        .credit(image.getCredit())
                        .build())
                .toList();
        var upcomingConcerts = festivalRepository.findByVenueIdAndStartDateGreaterThanEqual(id, java.time.LocalDate.now()).stream()
                .map(festival -> VenueUpcomingConcertInfo.builder()
                        .id(festival.getId())
                        .title(festival.getTitle())
                        .startDate(festival.getStartDate())
                        .build())
                .toList();
        var blocked = blockService.getBlockedIds(viewerId);
        var reviews = venueReviewRepository.findByVenueIdAndDeletedAtIsNullAndHiddenAtIsNull(id).stream()
                .filter(review -> !blocked.contains(review.getUserId()))
                .map(review -> VenueReviewInfo.builder()
                        .id(review.getId())
                        .authorId(review.getUserId())
                        .nickname(userRepository.findById(review.getUserId())
                                .map(com.pickstage.backend.entity.User::getNickname)
                                .orElse(null))
                        .rating(review.getRating())
                        .content(review.getContent())
                        .viewInfo(review.getViewInfo())
                        .standingTip(review.getStandingTip())
                        .seatSection(review.getSeatSection())
                        .createdAt(review.getCreatedAt())
                        .images(reviewImageRepository.findByReviewIdOrderBySortOrderAsc(review.getId()).stream()
                                .map(ReviewImage::getImageUrl)
                                .toList())
                        .build())
                .toList();
        return VenueDetailResponse.builder()
                .id(venue.getId())
                .name(venue.getName())
                .address(venue.getAddress())
                .region(venue.getRegion())
                .latitude(venue.getLatitude())
                .longitude(venue.getLongitude())
                .capacity(venue.getCapacity())
                .transportInfo(venue.getTransportInfo())
                .facilities(venue.getFacilities())
                .images(images)
                .upcomingConcerts(upcomingConcerts)
                .reviews(reviews)
                .build();
    }
}
