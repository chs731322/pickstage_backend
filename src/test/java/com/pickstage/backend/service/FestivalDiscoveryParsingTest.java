package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.pickstage.backend.entity.Artist;

class FestivalDiscoveryParsingTest {

    @Test
    void 상세의_축제_여부_포스터_예매처를_읽는다() throws Exception {
        var detail = KopisPerformanceService.parseFullDetail("""
                <dbs><db><mt20id>PF1</mt20id><prfnm>겨울 축제</prfnm><prfpdfrom>2027.01.02</prfpdfrom><prfpdto>2027.01.03</prfpdto>
                <fcltynm>올림픽공원 (올림픽홀)</fcltynm><prfcast>가수A, 가수B 등</prfcast><pcseguidance>전석 30,000원</pcseguidance>
                <poster>http://www.kopis.or.kr/upload/a.gif</poster><area>서울특별시</area><festival>Y</festival>
                <relates><relate><relatenm>티켓링크</relatenm><relateurl>https://a.example/1</relateurl></relate></relates></db></dbs>
                """).orElseThrow();

        assertTrue(detail.festival());
        assertEquals(LocalDate.of(2027, 1, 2), detail.start());
        assertEquals("https://www.kopis.or.kr/upload/a.gif", detail.posterUrl());
        assertEquals(List.of("가수A", "가수B"), detail.performance().cast());
        assertEquals("티켓링크", detail.performance().vendors().get(0).name());
    }

    @Test
    void 예매처가_relate로_묶이지_않아도_읽는다() throws Exception {
        var detail = KopisPerformanceService.parseFullDetail("""
                <dbs><db><mt20id>PF1</mt20id><prfnm>a</prfnm><relates>
                <relatenm>대학로티켓</relatenm><relateurl>https://a.example/1</relateurl>
                <relateurl>https://a.example/2</relateurl></relates></db></dbs>
                """).orElseThrow();

        assertEquals(2, detail.performance().vendors().size());
        assertEquals("대학로티켓", detail.performance().vendors().get(0).name());
    }

    @Test
    void 오류_코드가_오면_공연_없음으로_넘기지_않는다() {
        assertThrows(IllegalStateException.class, () -> KopisPerformanceService
                .parseList("<dbs><db><returncode>02</returncode><errmsg>SERVICE KEY</errmsg></db></dbs>"));
    }

    @Test
    void 공연장_표기와_지역을_나눈다() {
        assertEquals(List.of("올림픽공원", "올림픽홀"), FestivalDraftService.venueNameParts("올림픽공원 (올림픽홀)"));
        assertEquals(List.of("예스24 라이브홀 (구. 악스코리아)", "예스24 라이브홀"),
                FestivalDraftService.venueNameParts("예스24 라이브홀 (구. 악스코리아) (예스24 라이브홀)"));
        assertEquals(List.of("롤링홀"), FestivalDraftService.venueNameParts("롤링홀"));
        assertEquals("충북", FestivalDraftService.regionOf("충청북도"));
        assertEquals("전북", FestivalDraftService.regionOf("전북특별자치도"));
        assertEquals("경기", FestivalDraftService.regionOf("경기도"));
    }

    @Test
    void 제목에서_우리_아티스트를_찾는다() {
        List<Artist> artists = List.of(Artist.builder().name("혁오").englishName("HYUKOH").build(),
                Artist.builder().name("데이브레이크").build(), Artist.builder().name("Love").build(),
                Artist.builder().name("NELL").build(), Artist.builder().name("이적").build());

        assertEquals(List.of("혁오"), ArtistTitleMatcher.artistsIn("HYUKOH [33] TOUR - SEOUL", artists));
        assertEquals(List.of("데이브레이크"), ArtistTitleMatcher.artistsIn("2026데이브레이크 콘서트", artists));
        assertEquals(List.of("NELL"), ArtistTitleMatcher.artistsIn("NELL의 계절", artists));
        // 흔한 말, 다른 말 속에 섞인 두 글자 이름은 치지 않는다
        assertTrue(ArtistTitleMatcher.artistsIn("Love Concert 흔적이적힌밤 Snellville", artists).isEmpty());
    }
}
