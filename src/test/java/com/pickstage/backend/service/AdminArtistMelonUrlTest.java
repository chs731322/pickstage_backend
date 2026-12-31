package com.pickstage.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AdminArtistMelonUrlTest {

    private static final String SAVED = "https://www.melon.com/artist/timeline.htm?artistId=672375";

    private String melonOrKeep(String value, String current) {
        return ReflectionTestUtils.invokeMethod(AdminArtistService.class, "melonOrKeep", value, current);
    }

    @Test
    void 어느_화면의_주소든_artistId만_남긴다() {
        assertEquals(SAVED, melonOrKeep("https://www.melon.com/artist/song.htm?artistId=672375#params", null));
        assertEquals(SAVED, melonOrKeep("  m2.melon.com/artist/detail.htm?menuId=1&artistId=672375  ", null));
    }

    @Test
    void 안_보내면_그대로_두고_빈칸이면_지운다() {
        assertEquals(SAVED, melonOrKeep(null, SAVED));
        assertNull(melonOrKeep(" ", SAVED));
    }

    @Test
    void 멜론_아티스트_주소가_아니면_거절한다() {
        assertThrows(IllegalArgumentException.class, () -> melonOrKeep("https://evil.com/artist/a.htm?artistId=1", null));
        assertThrows(IllegalArgumentException.class, () -> melonOrKeep("https://www.melon.com/song/detail.htm?songId=1", null));
        assertThrows(IllegalArgumentException.class, () -> melonOrKeep("javascript:alert(1)", null));
    }
}
