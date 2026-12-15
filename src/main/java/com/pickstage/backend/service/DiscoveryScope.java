package com.pickstage.backend.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

// 새 공연 찾기에서 어떤 공연을 후보로 볼지 정하는 규칙.
// 우리는 페스티벌(인디·밴드)·힙합·아이돌만 다룬다. KOPIS "대중음악"에는 재즈·트로트·클래식도 섞여 있어 걸러낸다.
final class DiscoveryScope {

    // 제목이나 출연진에 이런 말이 있으면 다루지 않는 장르로 본다
    private static final Pattern OUT_OF_SCOPE = Pattern.compile(
            "재즈|\\bjazz\\b|트로트|트롯|\\btrot\\b|클래식|classical|오케스트라|orchestra|심포니|필하모닉|시향|국악|판소리|"
                    + "뮤지컬|오페라|성악|합창|크로스오버|탱고|월드뮤직|가요무대|전국노래자랑|ccm|찬양|워십|가스펠|"
                    + "어린이|키즈|패밀리뮤직|동요|팝스오케스트라",
            Pattern.CASE_INSENSITIVE);

    private DiscoveryScope() {
    }

    // 제목·출연진 이름 어디에도 다루지 않는 장르를 뜻하는 말이 없으면 true
    static boolean isInScope(String title, List<String> cast) {
        if (OUT_OF_SCOPE.matcher(nullToEmpty(title)).find()) {
            return false;
        }
        if (cast == null) {
            return true;
        }
        return cast.stream().noneMatch(name -> OUT_OF_SCOPE.matcher(nullToEmpty(name)).find());
    }

    // 날짜가 겹치고 공연장이 같으면 같은 공연으로 본다. KOPIS는 한 공연을 여러 번 올리기도 한다.
    static boolean sameSlot(LocalDate startA, LocalDate endA, String venueA, LocalDate startB, LocalDate endB, String venueB) {
        if (startA == null || endA == null || startB == null || endB == null) {
            return false;
        }
        boolean overlap = !startA.isAfter(endB) && !startB.isAfter(endA);
        return overlap && sameVenue(venueA, venueB);
    }

    static boolean sameVenue(String a, String b) {
        String left = ArtistMatchService.normalize(a);
        String right = ArtistMatchService.normalize(b);
        return left.length() >= 3 && right.length() >= 3 && (left.contains(right) || right.contains(left));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
