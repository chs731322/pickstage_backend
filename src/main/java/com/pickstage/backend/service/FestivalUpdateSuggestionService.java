package com.pickstage.backend.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pickstage.backend.dto.FestivalDraftRequest;
import com.pickstage.backend.dto.FestivalDraftResponse;
import com.pickstage.backend.dto.FestivalDraftResponse.TicketDraft;
import com.pickstage.backend.dto.FestivalUpdateSuggestionResponse;
import com.pickstage.backend.dto.LineupRequest;
import com.pickstage.backend.entity.Artist;
import com.pickstage.backend.entity.Festival;
import com.pickstage.backend.entity.FestivalArtist;
import com.pickstage.backend.entity.FestivalTicket;
import com.pickstage.backend.entity.FestivalUpdateSuggestion;
import com.pickstage.backend.entity.FestivalUpdateSuggestion.Status;
import com.pickstage.backend.entity.FestivalUpdateSuggestion.Type;
import com.pickstage.backend.entity.User;
import com.pickstage.backend.repository.FestivalArtistRepository;
import com.pickstage.backend.repository.FestivalRepository;
import com.pickstage.backend.repository.FestivalTicketRepository;
import com.pickstage.backend.repository.FestivalUpdateSuggestionRepository;
import com.pickstage.backend.repository.UserRepository;
import com.pickstage.backend.service.FestivalDiffService.ArtistCandidate;

// 이미 등록한 공연의 새 공지를 읽어 "새로 생긴 것"만 제안으로 쌓고, 관리자가 승인하면 공연에 반영한다. (삭제는 하지 않는다)
@Service
public class FestivalUpdateSuggestionService {

    // 함께 서는 표시: + & × ✕, 앞뒤를 띄운 x
    private static final Pattern COLLABORATION = Pattern.compile("\\s*[+＋&＆×✕✖]\\s*|\\s+[xX]\\s+");

    private final FestivalUpdateSuggestionRepository suggestionRepository;
    private final FestivalRepository festivalRepository;
    private final FestivalArtistRepository festivalArtistRepository;
    private final FestivalTicketRepository festivalTicketRepository;
    private final UserRepository userRepository;
    private final FestivalDraftService festivalDraftService;
    private final ArtistMatchService artistMatchService;

    public FestivalUpdateSuggestionService(FestivalUpdateSuggestionRepository suggestionRepository,
            FestivalRepository festivalRepository, FestivalArtistRepository festivalArtistRepository,
            FestivalTicketRepository festivalTicketRepository, UserRepository userRepository,
            FestivalDraftService festivalDraftService, ArtistMatchService artistMatchService) {
        this.suggestionRepository = suggestionRepository;
        this.festivalRepository = festivalRepository;
        this.festivalArtistRepository = festivalArtistRepository;
        this.festivalTicketRepository = festivalTicketRepository;
        this.userRepository = userRepository;
        this.festivalDraftService = festivalDraftService;
        this.artistMatchService = artistMatchService;
    }

    // AI 호출이 오래 걸려서 @Transactional 을 걸지 않는다 (DB 연결을 붙잡지 않도록. 저장은 saveAll 이 한 번에 한다)
    public List<FestivalUpdateSuggestionResponse> createSuggestions(Long adminId, Long festivalId,
            FestivalDraftRequest request) {
        requireAdmin(adminId);
        Festival festival = findFestival(festivalId);
        FestivalDraftResponse found = festivalDraftService.createDraft(adminId,
                withTitle(request, festival.getTitle()));

        return saveFromDraft(festival, found, found.getDraft().getTickets()).stream()
                .map(s -> FestivalUpdateSuggestionResponse.of(s, festival.getTitle()))
                .toList();
    }

    // 멜론 예매 페이지를 읽은 결과를 제안으로 저장한다. 그 페이지의 것이므로 멜론 티켓만 담는다.
    public List<FestivalUpdateSuggestion> addFromMelonPage(Festival festival, FestivalDraftResponse found) {
        List<TicketDraft> melonOnly = found.getDraft().getTickets().stream()
                .filter(ticket -> FestivalDiffService.vendorKey(ticket.getVendorName()).equals("melon"))
                .toList();
        return saveFromDraft(festival, found, melonOnly);
    }

    private List<FestivalUpdateSuggestion> saveFromDraft(Festival festival, FestivalDraftResponse found, List<TicketDraft> tickets) {
        // 새 아티스트: 공지의 라인업과 출연 날짜
        List<ArtistCandidate> candidates = found.getArtistMatches().stream()
                .map(match -> new ArtistCandidate(match.getName(), match.getArtistId()))
                .toList();
        Map<String, LocalDate> dates = new HashMap<>();
        for (LineupRequest entry : found.getDraft().getLineup()) {
            if (entry.getPerformanceDate() != null) {
                dates.putIfAbsent(ArtistMatchService.normalize(entry.getArtistName()), entry.getPerformanceDate());
            }
        }

        return saveNew(festival, candidates, dates, tickets);
    }

    // 자동 확인(KOPIS)에서 찾은 것을 제안으로 저장한다.
    // 가격 이름은 출처마다 달라서("전석"과 "일반" 등), 티켓은 아직 없는 예매처의 것만 제안한다.
    public List<FestivalUpdateSuggestion> addFromSource(Festival festival, List<String> artistNames, List<TicketDraft> tickets) {
        // KOPIS 출연진은 밴드를 멤버 개인 이름으로 주는 경우가 많아서, 이미 등록된 아티스트만 제안한다
        List<ArtistCandidate> candidates = artistNames.stream()
                .flatMap(name -> artistMatchService.find(name).stream()
                        .map(artist -> new ArtistCandidate(name, artist.getId())))
                .toList();

        List<FestivalTicket> current = festivalTicketRepository.findByFestivalIdOrderBySortOrderAsc(festival.getId());
        Set<String> vendors = new HashSet<>(bookingLinks(festival, current).keySet());
        current.forEach(ticket -> vendors.add(FestivalDiffService.vendorKey(ticket.getVendorName())));
        List<TicketDraft> newVendorTickets = tickets.stream()
                .filter(ticket -> !vendors.contains(FestivalDiffService.vendorKey(ticket.getVendorName())))
                .toList();

        return saveNew(festival, candidates, new HashMap<>(), newVendorTickets);
    }

    // 이미 있는 것과 이미 제안했던 것을 빼고 대기 제안으로 저장한다
    private List<FestivalUpdateSuggestion> saveNew(Festival festival, List<ArtistCandidate> candidates,
            Map<String, LocalDate> dates, List<TicketDraft> tickets) {
        Long festivalId = festival.getId();
        List<FestivalArtist> lineup = festivalArtistRepository.findByFestivalId(festivalId);
        Set<Long> currentArtistIds = artistIds(lineup);
        Set<String> currentKeys = FestivalDiffService.lineupKeys(lineup);

        List<FestivalUpdateSuggestion> already = suggestionRepository.findByFestivalIdAndStatusIn(festivalId,
                List.of(Status.PENDING, Status.REJECTED));

        // 이미 제안했던 아티스트: 표기가 달라도(괄호 표기 등) 다시 제안하지 않는다
        Set<String> suggestedNames = new HashSet<>();
        Set<Long> suggestedIds = new HashSet<>();
        for (FestivalUpdateSuggestion s : already) {
            if (s.getType() == Type.LINEUP) {
                suggestedNames.addAll(ArtistMatchService.nameKeys(s.getArtistName()));
                if (s.getArtistId() != null) {
                    suggestedIds.add(s.getArtistId());
                }
            }
        }

        // 새 티켓: 등록된 티켓 + 이미 제안했던 티켓과 비교
        List<FestivalTicket> known = new ArrayList<>(festivalTicketRepository.findByFestivalIdOrderBySortOrderAsc(festivalId));
        for (FestivalUpdateSuggestion s : already) {
            if (s.getType() == Type.TICKET) {
                known.add(FestivalTicket.builder().vendorName(s.getVendorName()).label(s.getLabel()).build());
            }
        }

        List<FestivalUpdateSuggestion> suggestions = new ArrayList<>();
        // 같은 사람의 다른 표기를 먼저 합친 뒤에, 이미 있는 아티스트를 뺀다
        // (합치지 않으면 라인업에 있는 사람의 다른 표기가 "새 아티스트"로 올라온다)
        List<ArtistCandidate> merged = new ArrayList<>();
        for (List<ArtistCandidate> group : FestivalDiffService.groupSameArtist(splitCollaborations(candidates, dates))) {
            ArtistCandidate chosen = FestivalDiffService.representative(group);
            // 날짜는 어느 표기에 붙어 있었든 남긴 표기로 옮긴다
            group.stream()
                    .map(c -> dates.get(ArtistMatchService.normalize(c.name())))
                    .filter(date -> date != null)
                    .findFirst()
                    .ifPresent(date -> dates.put(ArtistMatchService.normalize(chosen.name()), date));
            boolean suggestedBefore = group.stream().anyMatch(c ->
                    (c.artistId() != null && suggestedIds.contains(c.artistId()))
                            || ArtistMatchService.nameKeys(c.name()).stream().anyMatch(suggestedNames::contains));
            if (!suggestedBefore) {
                merged.add(chosen);
            }
        }
        for (ArtistCandidate artist : FestivalDiffService.newArtists(currentArtistIds, merged)) {
            if (FestivalDiffService.isInLineup(currentArtistIds, currentKeys, artist.artistId(), artist.name())) {
                continue;
            }
            suggestions.add(lineupSuggestion(festivalId, artist, dates.get(ArtistMatchService.normalize(artist.name()))));
        }
        // 공지에는 보통 링크가 없어서, 이 공연에 이미 등록된 같은 예매처의 링크로 채운다
        Map<String, String> links = bookingLinks(festival, known);
        for (TicketDraft ticket : FestivalDiffService.newTickets(known, tickets)) {
            suggestions.add(ticketSuggestion(festivalId, withBookingUrl(ticket, links)));
        }

        suggestionRepository.saveAll(suggestions);
        return suggestions;
    }

    // "타이거JK + 윤미래"처럼 묶인 이름은, 그 이름의 아티스트가 없고 나눈 이름이 모두 이미 있을 때만 한 명씩으로 바꾼다.
    // (하나라도 없으면 팀 이름일 수 있어서 그대로 두고 관리자가 판단한다)
    private List<ArtistCandidate> splitCollaborations(List<ArtistCandidate> candidates, Map<String, LocalDate> dates) {
        List<ArtistCandidate> result = new ArrayList<>();
        for (ArtistCandidate candidate : candidates) {
            String[] parts = candidate.artistId() == null ? COLLABORATION.split(candidate.name().trim()) : new String[0];
            List<ArtistCandidate> split = new ArrayList<>();
            for (String part : parts.length > 1 ? parts : new String[0]) {
                artistMatchService.find(part)
                        .ifPresent(artist -> split.add(new ArtistCandidate(artist.getName(), artist.getId())));
            }
            if (parts.length > 1 && split.size() == parts.length) {
                LocalDate date = dates.get(ArtistMatchService.normalize(candidate.name()));
                if (date != null) {
                    split.forEach(artist -> dates.putIfAbsent(ArtistMatchService.normalize(artist.name()), date));
                }
                result.addAll(split);
            } else {
                result.add(candidate);
            }
        }
        return result;
    }

    public List<FestivalUpdateSuggestionResponse> getSuggestions(Long adminId, Status status) {
        requireAdmin(adminId);
        List<FestivalUpdateSuggestion> suggestions = suggestionRepository.findByStatusOrderByCreatedAtDesc(status);

        Map<Long, Festival> festivals = new HashMap<>();
        festivalRepository
                .findAllById(suggestions.stream().map(FestivalUpdateSuggestion::getFestivalId).distinct().toList())
                .forEach(festival -> festivals.put(festival.getId(), festival));
        // 제안한 뒤에 라인업에 들어간 아티스트는 대기 목록에서 뺀다
        Set<Long> registered = status == Status.PENDING ? alreadyInLineup(suggestions) : Set.of();

        // 비교 화면의 묶음 제목에 쓰도록 공연 기간도 함께 보낸다
        return suggestions.stream()
                .filter(s -> !registered.contains(s.getId()))
                .map(s -> {
                    Festival festival = festivals.get(s.getFestivalId());
                    return FestivalUpdateSuggestionResponse.of(s, festival == null ? null : festival.getTitle()).toBuilder()
                            .festivalStartDate(festival == null ? null : festival.getStartDate())
                            .festivalEndDate(festival == null ? null : festival.getEndDate())
                            .build();
                })
                .toList();
    }

    // 라인업 제안 중에서 그 공연에 이미 있는 아티스트를 가리키는 것의 id
    private Set<Long> alreadyInLineup(List<FestivalUpdateSuggestion> suggestions) {
        Map<Long, List<FestivalUpdateSuggestion>> byFestival = suggestions.stream()
                .filter(s -> s.getType() == Type.LINEUP)
                .collect(Collectors.groupingBy(FestivalUpdateSuggestion::getFestivalId));

        Set<Long> result = new HashSet<>();
        byFestival.forEach((festivalId, items) -> {
            List<FestivalArtist> lineup = festivalArtistRepository.findByFestivalId(festivalId);
            Set<Long> ids = artistIds(lineup);
            Set<String> keys = FestivalDiffService.lineupKeys(lineup);
            for (FestivalUpdateSuggestion s : items) {
                // 별칭으로만 이어지는 이름("블랙넛" -> Black Nut)은 아티스트를 찾아서 id 로 비교한다
                boolean found = FestivalDiffService.isInLineup(ids, keys, s.getArtistId(), s.getArtistName())
                        || artistMatchService.find(s.getArtistName())
                                .map(artist -> ids.contains(artist.getId()))
                                .orElse(false);
                if (found) {
                    result.add(s.getId());
                }
            }
        });
        return result;
    }

    private static Set<Long> artistIds(List<FestivalArtist> lineup) {
        return lineup.stream().map(link -> link.getArtist().getId()).collect(Collectors.toSet());
    }

    @Transactional
    public void approve(Long adminId, Long suggestionId) {
        approve(adminId, suggestionId, null);
    }

    // replaceTicketId 가 있으면 티켓을 새로 더하지 않고 그 티켓을 덮어쓴다
    @Transactional
    public void approve(Long adminId, Long suggestionId, Long replaceTicketId) {
        requireAdmin(adminId);
        FestivalUpdateSuggestion suggestion = findPending(suggestionId);
        Festival festival = findFestival(suggestion.getFestivalId());
        if (suggestion.getType() == Type.LINEUP) {
            addArtist(festival, suggestion);
        } else if (replaceTicketId != null) {
            replaceTicket(festival, suggestion, replaceTicketId);
        } else {
            addTicket(festival, suggestion);
        }
        suggestion.handle(Status.APPROVED, adminId);
    }

    @Transactional
    public void reject(Long adminId, Long suggestionId) {
        requireAdmin(adminId);
        FestivalUpdateSuggestion suggestion = findPending(suggestionId);
        suggestion.handle(Status.REJECTED, adminId);
    }

    // ---- 제안 만들기 ----

    private FestivalUpdateSuggestion lineupSuggestion(Long festivalId, ArtistCandidate artist,
            LocalDate performanceDate) {
        return FestivalUpdateSuggestion.builder()
                .festivalId(festivalId)
                .type(Type.LINEUP)
                .artistName(artist.name())
                .status(Status.PENDING)
                .artistId(artist.artistId())
                .performanceDate(performanceDate)
                .createdAt(LocalDateTime.now())
                .build();
    }

    private FestivalUpdateSuggestion ticketSuggestion(Long festivalId, TicketDraft ticket) {
        return FestivalUpdateSuggestion.builder()
                .festivalId(festivalId)
                .type(Type.TICKET)
                .status(Status.PENDING)
                .label(ticket.getLabel())
                .vendorName(ticket.getVendorName())
                .price(ticket.getPrice())
                .bookingUrl(ticket.getBookingUrl())
                .openAt(ticket.getOpenAt())
                .createdAt(LocalDateTime.now())
                .build();
    }

    // 예매처별 예매 링크: 등록된 티켓의 링크, 그리고 공연의 대표 예매 링크
    private static Map<String, String> bookingLinks(Festival festival, List<FestivalTicket> known) {
        Map<String, String> links = new HashMap<>();
        for (FestivalTicket ticket : known) {
            if (ticket.getBookingUrl() != null && !ticket.getBookingUrl().isBlank()) {
                links.putIfAbsent(FestivalDiffService.vendorKey(ticket.getVendorName()), ticket.getBookingUrl());
            }
        }
        String main = festival.getBookingUrl();
        if (main != null && !main.isBlank()) {
            String vendor = TicketPageService.vendorNameOf(main);
            if (vendor != null) {
                links.putIfAbsent(FestivalDiffService.vendorKey(vendor), main);
            }
        }
        return links;
    }

    private static TicketDraft withBookingUrl(TicketDraft ticket, Map<String, String> links) {
        if (ticket.getBookingUrl() != null && !ticket.getBookingUrl().isBlank()) {
            return ticket;
        }
        return TicketDraft.builder()
                .label(ticket.getLabel())
                .vendorName(ticket.getVendorName())
                .price(ticket.getPrice())
                .bookingUrl(links.get(FestivalDiffService.vendorKey(ticket.getVendorName())))
                .openAt(ticket.getOpenAt())
                .build();
    }

    // ---- 승인했을 때 공연에 반영 ----

    private void addArtist(Festival festival, FestivalUpdateSuggestion suggestion) {
        Artist artist = artistMatchService.findOrCreate(suggestion.getArtistName());
        if (festivalArtistRepository.existsLink(festival.getId(), artist.getId())) {
            return;
        }
        festivalArtistRepository.save(FestivalArtist.builder()
                .festival(festival)
                .artist(artist)
                .isHeadliner(false)
                .performanceDate(suggestion.getPerformanceDate())
                .billingOrder(festivalArtistRepository.findByFestivalId(festival.getId()).size() + 1)
                .source("admin")
                .build());
    }

    private void addTicket(Festival festival, FestivalUpdateSuggestion suggestion) {
        // 승인하는 사이에 직접 넣었을 수 있어서 한 번 더 확인한다 (같은 티켓이 있으면 더하지 않는다)
        List<FestivalTicket> current = festivalTicketRepository.findByFestivalIdOrderBySortOrderAsc(festival.getId());
        if (FestivalDiffService.hasSameTicket(current, suggestion.getVendorName(), suggestion.getLabel())) {
            return;
        }
        FestivalTicketSummary.add(festival, suggestion.getOpenAt(), suggestion.getBookingUrl(), LocalDateTime.now());
        festivalTicketRepository.save(FestivalTicket.builder()
                .festival(festival)
                .label(suggestion.getLabel())
                .vendorName(suggestion.getVendorName())
                .price(suggestion.getPrice())
                .bookingUrl(suggestion.getBookingUrl())
                .openAt(suggestion.getOpenAt())
                .sortOrder(current.size())
                .build());
    }

    private void replaceTicket(Festival festival, FestivalUpdateSuggestion suggestion, Long ticketId) {
        FestivalTicket ticket = festivalTicketRepository.findById(ticketId)
                .filter(found -> festival.getId().equals(found.getFestival().getId()))
                .orElseThrow(() -> new IllegalStateException("덮어쓸 티켓을 찾을 수 없어요. 새로고침한 뒤 다시 해주세요."));
        String oldUrl = ticket.getBookingUrl();
        ticket.overwrite(suggestion.getLabel(), suggestion.getVendorName(), suggestion.getPrice(),
                suggestion.getBookingUrl(), suggestion.getOpenAt());

        // 공연의 대표 예매 링크가 바꾸기 전 티켓의 링크였다면 새 링크로 바꾼다
        if (oldUrl != null && oldUrl.equals(festival.getBookingUrl())) {
            festival.setBookingUrl(ticket.getBookingUrl());
        }
        List<FestivalTicket> current = festivalTicketRepository.findByFestivalIdOrderBySortOrderAsc(festival.getId());
        FestivalTicketSummary.apply(festival,
                current.stream().map(FestivalTicket::getOpenAt).toList(),
                current.stream().map(FestivalTicket::getBookingUrl).toList(),
                LocalDateTime.now());
    }

    // ---- 공통 ----

    // 승인·거절은 대기 중인 제안만 할 수 있다 (두 번 반영되지 않게)
    private FestivalUpdateSuggestion findPending(Long suggestionId) {
        FestivalUpdateSuggestion suggestion = suggestionRepository.findById(suggestionId)
                .orElseThrow(() -> new IllegalStateException("존재하지 않는 제안입니다."));
        if (suggestion.getStatus() != Status.PENDING) {
            throw new IllegalStateException("이미 처리한 제안입니다.");
        }
        return suggestion;
    }

    private Festival findFestival(Long festivalId) {
        return festivalRepository.findById(festivalId)
                .orElseThrow(() -> new IllegalStateException("존재하지 않는 공연입니다."));
    }

    // 초안 생성은 공연명이 없으면 실패하므로, 이미 아는 공연명을 앞에 붙여 준다
    private static FestivalDraftRequest withTitle(FestivalDraftRequest request, String title) {
        boolean hasText = request.getText() != null && !request.getText().isBlank();
        boolean hasImage = request.getImageBase64() != null && !request.getImageBase64().isBlank();
        if (!hasText && !hasImage) {
            throw new IllegalArgumentException("공지 글이나 이미지를 넣어주세요.");
        }
        String text = "공연명: " + title + "\n" + (hasText ? request.getText() : "");
        return new FestivalDraftRequest(text, request.getImageBase64(), request.getImageMimeType());
    }

    private void requireAdmin(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("사용자를 찾을 수 없습니다."));
        if (!user.getRole().equals(User.Role.admin)) {
            throw new AccessDeniedException("관리자 권한이 없습니다.");
        }
    }
}
