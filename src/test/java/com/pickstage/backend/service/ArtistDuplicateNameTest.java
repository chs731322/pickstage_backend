package com.pickstage.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.pickstage.backend.entity.Artist;
import com.pickstage.backend.repository.ArtistRepository;
import com.pickstage.backend.service.FestivalDiffService.ArtistCandidate;

class ArtistDuplicateNameTest {

    private static ArtistCandidate artist(String name, Long id) {
        return new ArtistCandidate(name, id);
    }

    private static List<ArtistCandidate> merge(ArtistCandidate... candidates) {
        return FestivalDiffService.groupSameArtist(List.of(candidates)).stream()
                .map(FestivalDiffService::representative)
                .toList();
    }

    @Test
    void 괄호_표기와_짧은_표기는_한_사람으로_합치고_등록된_쪽을_남긴다() {
        assertThat(merge(artist("던말릭 (DON MALIK)", 7L), artist("던말릭", null)))
                .containsExactly(artist("던말릭 (DON MALIK)", 7L));
        assertThat(merge(artist("TRADE L (트레이드 엘)", 3L), artist("TRADE L", 3L))).hasSize(1);
        assertThat(merge(artist("BewhY", 5L), artist("BewhY (비와이)", 5L))).hasSize(1);
    }

    @Test
    void 둘_다_새_이름이면_괄호_없는_표기를_남긴다() {
        assertThat(merge(artist("JAEHA (재하)", null), artist("JAEHA", null)))
                .containsExactly(artist("JAEHA", null));
        assertThat(merge(artist("Skyminhyuk", null), artist("스카이민혁 (Skyminhyuk)", null), artist("스카이민혁", null)))
                .hasSize(1);
    }

    @Test
    void 이름이_다르거나_서로_다른_아티스트면_합치지_않는다() {
        assertThat(merge(artist("GGM Soulja", null), artist("GGM Kimbo", null))).hasSize(2);
        assertThat(merge(artist("진 (JIN)", 1L), artist("JIN", 2L))).hasSize(2);
        assertThat(merge(artist("(여자)아이들", null), artist("아이들", null))).hasSize(2);
    }

    @Test
    void 새로_만들_때는_괄호를_떼고_영문명을_따로_둔다() {
        ArtistRepository repository = mock(ArtistRepository.class);
        when(repository.findFirstByNormalizedName(any())).thenReturn(Optional.empty());
        when(repository.findByAlias(any())).thenReturn(Optional.empty());
        when(repository.findByNormalizedEnglishName(any())).thenReturn(List.of());
        when(repository.findFirstByName(any())).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        ArtistMatchService service = new ArtistMatchService(repository);

        Artist korean = service.findOrCreate("스카이민혁 (Skyminhyuk)");
        assertThat(korean.getName()).isEqualTo("스카이민혁");
        assertThat(korean.getEnglishName()).isEqualTo("Skyminhyuk");
        assertThat(korean.getNormalizedName()).isEqualTo("스카이민혁");

        assertThat(service.findOrCreate("JAEHA (재하)").getName()).isEqualTo("JAEHA");
        assertThat(service.findOrCreate("(여자)아이들").getName()).isEqualTo("(여자)아이들");
    }
}
