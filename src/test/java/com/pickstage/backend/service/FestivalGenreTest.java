package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class FestivalGenreTest {

    @Test
    void 힙합_아티스트가_많으면_힙합() {
        assertEquals("hiphop", FestivalGenre.infer("어떤 페스티벌", List.of("hiphop", "hiphop", "rnb", "indie")));
    }

    @Test
    void 록_밴드가_세_팀_이상이고_대부분이면_록() {
        assertEquals("rock", FestivalGenre.infer("겨울 페스티벌", List.of("rock", "rock", "metal", "indie")));
    }

    @Test
    void 인디가_섞여_있으면_인디_밴드() {
        assertEquals("indie_band", FestivalGenre.infer("겨울 페스티벌", List.of("indie", "indie", "rock", "folk")));
    }

    @Test
    void 단독_콘서트는_밴드든_솔로든_인디_밴드() {
        assertEquals("indie_band", FestivalGenre.infer("나상현씨밴드 콘서트", List.of("rock")));
        assertEquals("indie_band", FestivalGenre.infer("이무진 콘서트", List.of("indie")));
    }

    @Test
    void 아이돌과_팝은_종합_DJ는_EDM() {
        assertEquals("general_music", FestivalGenre.infer("2am 콘서트", List.of("idol")));
        assertEquals("edm", FestivalGenre.infer("키라라 단독 콘서트", List.of("edm")));
    }

    @Test
    void 모르는_아티스트는_세지_않고_전부_모르면_제목으로_본다() {
        assertEquals("indie_band", FestivalGenre.infer("여름 인디 페스티벌", Arrays.asList(null, null)));
        assertEquals("hiphop", FestivalGenre.infer("RAPBEAT 2027", List.of()));
        assertEquals("rock", FestivalGenre.infer("히어로 락 페스티벌", List.of()));
        assertNull(FestivalGenre.infer("겨울 음악 축제", List.of()));
    }

    @Test
    void 제목_끝의_지역_표시는_뺀다() {
        assertEquals("최유리 콘서트: 머무름", FestivalDraftService.cleanTitle("최유리 콘서트: 머무름 [서울 (앵콜) ]"));
        assertEquals("데이브레이크 콘서트", FestivalDraftService.cleanTitle("데이브레이크 콘서트 [서울]"));
        assertEquals("2026 AKMU CONCERT [KSPO DOME]", FestivalDraftService.cleanTitle("2026 AKMU CONCERT [KSPO DOME]"));
    }
}
