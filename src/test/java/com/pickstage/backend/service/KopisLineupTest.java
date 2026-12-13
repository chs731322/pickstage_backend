package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class KopisLineupTest {

    private static final Set<String> KNOWN = Set.of("등록밴드", "게스트가수");

    private static List<String> pick(String title, List<String> cast, boolean festival, List<String> inTitle) {
        return KopisLineup.pick(title, cast, festival, inTitle, KNOWN::contains);
    }

    @Test
    void 단독_공연은_멤버_이름_대신_제목의_팀_이름을_쓴다() {
        assertEquals(List.of("혁오"), pick("HYUKOH 33 TOUR", List.of("오혁", "임동건", "임현제", "이인우"), false, List.of("혁오")));
    }

    @Test
    void 제목에_팀이_없으면_등록된_이름만_쓰고_모르는_이름_여럿은_넣지_않는다() {
        assertEquals(List.of("등록밴드"), pick("연말 콘서트", List.of("등록밴드", "멤버"), false, List.of()));
        assertEquals(List.of(), pick("연말 콘서트", List.of("멤버1", "멤버2"), false, List.of()));
        assertEquals(List.of("새가수"), pick("연말 콘서트", List.of("새가수"), false, List.of()));
    }

    @Test
    void 축제는_출연진을_그대로_쓴다() {
        List<String> cast = List.of("새밴드", "다른밴드");
        assertEquals(cast, pick("겨울 음악", cast, true, List.of()));
        assertEquals(cast, pick("겨울 뮤직 페스티벌", cast, false, List.of("새밴드")));
        assertEquals(List.of("등록밴드"), pick("겨울 페스타", List.of(), false, List.of("등록밴드")));
    }
}
