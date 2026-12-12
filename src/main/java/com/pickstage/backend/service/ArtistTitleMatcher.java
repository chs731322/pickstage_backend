package com.pickstage.backend.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.pickstage.backend.entity.Artist;

// 공연 제목에 우리 DB의 아티스트 이름이 들어 있는지 찾는다. KOPIS는 출연진 칸이 비어 있는 콘서트가 많다.
final class ArtistTitleMatcher {

    private static final int MAX_RESULTS = 5;
    // 공연 제목에 흔히 나오는 말이라 이름으로 치지 않는다
    private static final Set<String> COMMON_WORDS = Set.of("live", "the", "day", "show", "concert", "tour", "love", "festival",
            "stage", "night", "one", "new", "fan", "solo", "band", "club", "seoul", "busan", "music", "winter", "summer",
            "spring", "christmas", "콘서트", "페스티벌", "라이브", "서울", "부산", "우리", "사랑", "오늘", "여름", "겨울");

    private ArtistTitleMatcher() {
    }

    static List<String> artistsIn(String title, List<Artist> artists) {
        if (title == null || title.isBlank()) {
            return List.of();
        }
        String lower = title.toLowerCase(Locale.ROOT);
        String compact = lower.replaceAll("\\s+", "");
        Set<String> tokens = new LinkedHashSet<>(Arrays.asList(lower.split("[^\\p{L}\\p{N}]+")));
        List<String> found = new ArrayList<>();
        for (Artist artist : artists) {
            if (matches(artist.getName(), lower, compact, tokens) || matches(artist.getEnglishName(), lower, compact, tokens)) {
                found.add(artist.getName());
                if (found.size() >= MAX_RESULTS) {
                    break;
                }
            }
        }
        return found;
    }

    private static boolean matches(String name, String title, String compactTitle, Set<String> tokens) {
        if (name == null) {
            return false;
        }
        String lower = name.trim().toLowerCase(Locale.ROOT);
        if (lower.length() < 2 || COMMON_WORDS.contains(lower)) {
            return false;
        }
        boolean hangul = lower.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HANGUL);
        if (hangul) {
            String key = lower.replaceAll("\\s+", "");
            // 두 글자 이름("혁오")은 다른 말 속에 섞이기 쉬워서 따로 떨어져 있을 때만 인정한다
            return key.length() >= 3 ? compactTitle.contains(key) : tokens.contains(key);
        }
        if (lower.length() < 3) {
            return false;
        }
        return Pattern.compile("(?<![a-z0-9])" + Pattern.quote(lower) + "(?![a-z0-9])").matcher(title).find();
    }
}
