package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class DiscoveryScopeTest {

    @Test
    void 재즈와_트로트와_클래식은_범위_밖() {
        assertFalse(DiscoveryScope.isInScope("서울 재즈 페스티벌", null));
        assertFalse(DiscoveryScope.isInScope("전국 트로트 콘서트", null));
        assertFalse(DiscoveryScope.isInScope("가을 음악회", List.of("서울시립 오케스트라")));
    }

    @Test
    void 밴드_이름에_키즈가_들어가도_범위_안() {
        assertTrue(DiscoveryScope.isInScope("라이엇키즈 발매 전국투어", List.of("라이엇키즈")));
    }
}
