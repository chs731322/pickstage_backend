package com.pickstage.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.pickstage.backend.entity.Venue;

// 실제로 둘씩 생겼던 공연장 이름들
class VenueNameMatcherTest {

    private static Venue venue(String name, String address) {
        return Venue.builder().name(name).address(address).build();
    }

    private final Venue sangsang = venue("KT&G 상상마당 라이브홀", "서울특별시 마포구 어울마당로 65 (서교동)");
    private final Venue chuncheon = venue("KT&G 상상마당 춘천 아트센터", "강원도 춘천시 스포츠타운길399번길 25 (삼천동)");
    private final Venue yes24 = venue("예스24 라이브홀", "서울특별시 광진구 구천면로 20");
    private final List<Venue> venues = List.of(sangsang, chuncheon, yes24);

    @Test
    void 옛_이름이_붙어_있어도_같은_공연장이다() {
        assertThat(VenueNameMatcher.findByName(venues, "예스24 라이브홀 (구. 악스코리아)")).isSameAs(yes24);
        assertThat(VenueNameMatcher.findByName(venues, "예스24 라이브홀(구, 악스홀)")).isSameAs(yes24);
    }

    @Test
    void 지역_표시가_붙어도_주소가_같으면_같은_공연장이다() {
        assertThat(VenueNameMatcher.findSameFacility(venues, "KT&G 상상마당 라이브홀 [마포]", "서울 마포구 어울마당로 65"))
                .isSameAs(sangsang);
        assertThat(VenueNameMatcher.findSameFacility(venues, "KT&G 상상마당 [춘천]", "강원도 춘천시 스포츠타운길399번길 25"))
                .isSameAs(chuncheon);
    }

    @Test
    void 주소가_다르면_합치지_않는다() {
        assertThat(VenueNameMatcher.findSameFacility(venues, "KT&G 상상마당 라이브홀 [부산]", "부산광역시 부산진구 서면로 39"))
                .isNull();
        assertThat(VenueNameMatcher.findSameFacility(venues, "KT&G 상상마당 라이브홀 [마포]", null)).isNull();
    }

    @Test
    void 지역_표시가_없는_다른_이름은_주소가_같아도_합치지_않는다() {
        assertThat(VenueNameMatcher.findSameFacility(venues, "KT&G 상상마당 갤러리", "서울특별시 마포구 어울마당로 65"))
                .isNull();
        assertThat(VenueNameMatcher.findByName(venues, "KT&G 상상마당")).isNull();
    }
}
