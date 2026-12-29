package com.pickstage.backend.service;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.pickstage.backend.entity.Venue;

// 같은 공연장을 다르게 적은 이름을 알아본다. 못 알아보면 등록할 때마다 같은 공연장이 새로 생긴다.
final class VenueNameMatcher {

    // "(구. 악스코리아)", "(구, 신한카드 SOL페이 스퀘어)" 처럼 옛 이름을 덧붙인 것
    private static final Pattern FORMER_NAME = Pattern.compile("\\(\\s*구[\\s.,][^)]*\\)");
    // KOPIS가 이름 끝에 붙이는 지역 표시: "KT&G 상상마당 라이브홀 [마포]"
    private static final Pattern AREA_SUFFIX = Pattern.compile("\\[([^\\]]*)\\]\\s*$");

    private VenueNameMatcher() {
    }

    static String normalize(String name) {
        if (name == null) {
            return "";
        }
        return FORMER_NAME.matcher(name).replaceAll("")
                .replaceAll("[\\s·\\-_.,()\\[\\]]", "")
                .toLowerCase();
    }

    // 지역 표시나 옛 이름이 붙어 있는 이름인지
    static boolean isAnnotated(String name) {
        return name != null && (FORMER_NAME.matcher(name).find() || AREA_SUFFIX.matcher(name).find());
    }

    static Venue findByName(List<Venue> venues, String name) {
        String target = normalize(name);
        if (target.isEmpty()) {
            return null;
        }
        for (Venue venue : venues) {
            if (normalize(venue.getName()).equals(target)) {
                return venue;
            }
        }
        return null;
    }

    // KOPIS 이름의 지역 표시를 뗀 이름이 같고 주소도 같으면 같은 공연장이다.
    // "KT&G 상상마당 [춘천]"처럼 우리 이름에 지역이 들어간 경우("... 춘천 아트센터")도 함께 본다.
    // 주소를 함께 보는 까닭: 이름만 보면 서울과 부산의 같은 이름 공연장이 합쳐진다.
    static Venue findSameFacility(List<Venue> venues, String name, String address) {
        String targetAddress = normalizeAddress(address);
        Matcher suffix = name == null ? null : AREA_SUFFIX.matcher(name);
        if (targetAddress.isEmpty() || suffix == null || !suffix.find()) {
            return null;
        }
        String base = normalize(name.substring(0, suffix.start()));
        String withArea = base + normalize(suffix.group(1));
        if (base.isEmpty()) {
            return null;
        }
        for (Venue venue : venues) {
            String candidate = normalize(venue.getName());
            if (normalizeAddress(venue.getAddress()).equals(targetAddress)
                    && (candidate.equals(base) || candidate.startsWith(withArea))) {
                return venue;
            }
        }
        return null;
    }

    private static String normalizeAddress(String address) {
        if (address == null) {
            return "";
        }
        return address.replaceAll("\\([^)]*\\)", "")
                .replaceAll("특별자치시|특별자치도|특별시|광역시", "")
                .replaceAll("\\s", "");
    }
}
