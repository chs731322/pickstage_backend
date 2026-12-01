package com.pickstage.backend.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;

import com.pickstage.backend.dto.FestivalDraftResponse.TicketDraft;
import com.pickstage.backend.entity.FestivalArtist;
import com.pickstage.backend.entity.FestivalTicket;

public class FestivalDiffService {

    // artistId 가 null 이면 우리 DB에 아직 없는 아티스트
    public record ArtistCandidate(String name, Long artistId) {
    }

    public static List<ArtistCandidate> newArtists(Set<Long> currentIds, List<ArtistCandidate> extracted) {
        List<ArtistCandidate> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (ArtistCandidate candidate : extracted) {
            if (candidate.artistId() == null || !currentIds.contains(candidate.artistId())) {
                if (seen.add(ArtistMatchService.normalize(candidate.name())))
                    result.add(candidate);
            }
        }
        return result;
    }

    // 라인업에 이미 있는 아티스트의 이름 열쇠 (이름·영문명, 괄호 앞뒤 포함)
    static Set<String> lineupKeys(List<FestivalArtist> lineup) {
        Set<String> keys = new HashSet<>();
        for (FestivalArtist link : lineup) {
            keys.addAll(ArtistMatchService.nameKeys(link.getArtist().getName()));
            keys.addAll(ArtistMatchService.nameKeys(link.getArtist().getEnglishName()));
        }
        return keys;
    }

    // 이미 라인업에 있는 사람인지: id 가 같거나, 이름 표기 중 하나가 겹친다 ("수퍼비" = "수퍼비 (SUPERBEE)")
    static boolean isInLineup(Set<Long> currentIds, Set<String> currentKeys, Long artistId, String name) {
        if (artistId != null && currentIds.contains(artistId)) {
            return true;
        }
        return ArtistMatchService.nameKeys(name).stream().anyMatch(currentKeys::contains);
    }

    // 같은 사람을 다르게 적은 후보를 하나로 합친다.
    // "던말릭 (DON MALIK)"과 "던말릭"처럼 괄호 안팎의 이름이 겹치거나, 같은 아티스트 id 이면 한 사람이다.
    // 이미 DB에 있는 쪽(id 있음)을 남기고, 둘 다 새 이름이면 괄호 없는 표기를 남긴다.
    static List<List<ArtistCandidate>> groupSameArtist(List<ArtistCandidate> candidates) {
        List<List<ArtistCandidate>> groups = new ArrayList<>();
        for (ArtistCandidate candidate : candidates) {
            List<ArtistCandidate> merged = new ArrayList<>(List.of(candidate));
            for (var it = groups.iterator(); it.hasNext();) {
                List<ArtistCandidate> group = it.next();
                if (isSamePerson(group, merged)) {
                    merged.addAll(0, group);
                    it.remove();
                }
            }
            groups.add(merged);
        }
        return groups;
    }

    static ArtistCandidate representative(List<ArtistCandidate> group) {
        return group.stream().filter(c -> c.artistId() != null).findFirst()
                .or(() -> group.stream().filter(c -> ArtistMatchService.nameKeys(c.name()).size() == 1).findFirst())
                .orElse(group.get(0));
    }

    private static boolean isSamePerson(List<ArtistCandidate> a, List<ArtistCandidate> b) {
        Set<Long> aIds = ids(a), bIds = ids(b);
        // 서로 다른 아티스트로 이미 등록돼 있으면 이름이 겹쳐도 합치지 않는다
        if (!aIds.isEmpty() && !bIds.isEmpty()) {
            return aIds.stream().anyMatch(bIds::contains);
        }
        Set<String> keys = keys(a);
        return keys(b).stream().anyMatch(keys::contains);
    }

    private static Set<Long> ids(List<ArtistCandidate> group) {
        Set<Long> ids = new HashSet<>();
        group.forEach(c -> {
            if (c.artistId() != null) {
                ids.add(c.artistId());
            }
        });
        return ids;
    }

    private static Set<String> keys(List<ArtistCandidate> group) {
        Set<String> keys = new HashSet<>();
        group.forEach(c -> keys.addAll(ArtistMatchService.nameKeys(c.name())));
        return keys;
    }

    // 예매처와 권종 이름을 합쳐 "같은 티켓"인지 구별하는 열쇠를 만든다
    private static String ticketKey(String vendorName, String label) {
        return vendorKey(vendorName) + "|" + labelKey(label);
    }

    // 같은 티켓을 다르게 적어도 하나로 본다: "일반 양일권" = "2일권", "1일 입장권" = "일일권", "전석" = "일반"
    static String labelKey(String label) {
        return ArtistMatchService.normalize(TicketPageService.withoutPriceMenuText(label))
                .replaceAll("[()\\[\\]·\\-_/]", "")
                .replace("양일", "2일")
                .replace("일일", "1일")
                .replaceAll("일반|전석|티켓|입장|권", "");
    }

    // 이미 같은 티켓(예매처 + 이름)이 있는지
    static boolean hasSameTicket(List<FestivalTicket> current, String vendorName, String label) {
        String key = ticketKey(vendorName, label);
        return current.stream().anyMatch(ticket -> ticketKey(ticket.getVendorName(), ticket.getLabel()).equals(key));
    }

    private static final Set<String> TICKET_VENDORS = Set.of("nol", "melon", "yes24", "naver", "ticketlink");

    static boolean isTicketVendor(String vendorName) {
        return TICKET_VENDORS.contains(vendorKey(vendorName));
    }

    // 같은 예매처를 다르게 적어도 하나로 본다 (NOL / NOL티켓 / 놀티켓 / 인터파크 등)
    static String vendorKey(String vendorName) {
        String name = ArtistMatchService.normalize(vendorName);
        if (name.contains("nol") || name.contains("놀티켓") || name.contains("인터파크") || name.contains("interpark")) {
            return "nol";
        }
        if (name.contains("melon") || name.contains("멜론")) {
            return "melon";
        }
        if (name.contains("yes24") || name.contains("예스24")) {
            return "yes24";
        }
        if (name.contains("naver") || name.contains("네이버")) {
            return "naver";
        }
        if (name.contains("ticketlink") || name.contains("티켓링크")) {
            return "ticketlink";
        }
        return name;
    }

    public static List<TicketDraft> newTickets(List<FestivalTicket> current, List<TicketDraft> extracted) {
        Set<String> seen = new HashSet<>();
        for (FestivalTicket ticket : current) {
            seen.add(ticketKey(ticket.getVendorName(), ticket.getLabel()));
        }
        List<TicketDraft> result = new ArrayList<>();
        for (TicketDraft ticket : extracted) {
            if (seen.add(ticketKey(ticket.getVendorName(), ticket.getLabel()))) {
                result.add(ticket);
            }
        }
        return result;
    }
}