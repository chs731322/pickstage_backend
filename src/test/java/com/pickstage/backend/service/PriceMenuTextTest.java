package com.pickstage.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.pickstage.backend.dto.FestivalDraftResponse.Draft;
import com.pickstage.backend.dto.FestivalDraftResponse.TicketDraft;

class PriceMenuTextTest {

    @Test
    void 페이지_글에서_가격_상세보기_버튼_글자를_뺀다() {
        String text = TicketPageService.htmlToText("<div>가격 상세보기</div><li>R석 88,000원</li><span>가격상세보기 전석</span>");

        assertThat(text).doesNotContain("상세보기").contains("R석 88,000원").contains("전석");
        // 안내 문장은 건드리지 않는다
        assertThat(TicketPageService.withoutPriceMenuText("가격 상세 안내")).isEqualTo("가격 상세 안내");
    }

    @Test
    void 권종_이름에_섞인_것도_빼고_비면_일반으로_채운다() {
        Draft draft = Draft.builder()
                .tickets(List.of(
                        TicketDraft.builder().vendorName("멜론").label("가격 상세보기 R석").price(88000).build(),
                        TicketDraft.builder().vendorName("멜론").label("가격 상세보기").price(50000).build(),
                        TicketDraft.builder().vendorName("멜론").label("VIP석").price(99000).build()))
                .lineup(List.of())
                .build();

        Draft fixed = FestivalDraftService.withTicketFixes(draft, List.of(), new ArrayList<>());

        assertThat(fixed.getTickets()).extracting(TicketDraft::getLabel).containsExactly("R석", "일반", "VIP석");
    }

    @Test
    void 이미_들어간_것도_같은_권종으로_본다() {
        assertThat(FestivalDiffService.labelKey("가격 상세보기 R석")).isEqualTo(FestivalDiffService.labelKey("R석"));
    }
}
