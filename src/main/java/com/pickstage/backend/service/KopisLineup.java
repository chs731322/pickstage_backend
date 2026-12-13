package com.pickstage.backend.service;

import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

// KOPIS 출연진 칸은 팀 이름 대신 멤버 개인 이름을 적어 두는 경우가 많다. 새 공연의 라인업에 무엇을 넣을지 정한다.
final class KopisLineup {

    private static final Pattern FESTIVAL_TITLE = Pattern.compile("(?i)페스티벌|페스타|festival|festa");
    // 한 팀의 멤버라기에는 많은 인원
    private static final int BIG_CAST = 8;

    private KopisLineup() {
    }

    // festival: KOPIS의 축제 표시, artistsInTitle: 제목에서 찾은 우리 아티스트, known: 우리 DB에 있는 이름인지
    static List<String> pick(String title, List<String> cast, boolean festival, List<String> artistsInTitle,
            Predicate<String> known) {
        // 축제는 출연진이 팀 목록이므로 그대로 쓴다
        if (festival || FESTIVAL_TITLE.matcher(title).find() || cast.size() >= BIG_CAST) {
            return cast.isEmpty() ? artistsInTitle : cast;
        }
        // 단독 공연은 제목에 팀 이름이 있으면 그것을 쓴다 (출연진 칸은 멤버 이름일 수 있다)
        if (!artistsInTitle.isEmpty()) {
            return artistsInTitle;
        }
        List<String> registered = cast.stream().filter(known).toList();
        if (!registered.isEmpty()) {
            return registered;
        }
        // 모르는 이름이 여럿이면 멤버 이름일 가능성이 커서 넣지 않는다
        return cast.size() == 1 ? cast : List.of();
    }
}
