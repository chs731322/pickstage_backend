package com.pickstage.backend.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

// KOPIS에는 세부 장르가 없어서, 라인업 아티스트의 장르와 공연 제목으로 공연 장르를 추정한다.
// 반환값은 festivals.genre 에 들어가는 값이고, 단서가 전혀 없으면 null.
final class FestivalGenre {

    private enum Family { BAND, ROCK, HIPHOP, EDM, JAZZ, GENERAL }

    // 아티스트 장르(artists.genre_primary) -> 계열. 록·인디는 BAND 안에서 다시 나눈다.
    private static final Map<String, Family> FAMILY = Map.ofEntries(
            Map.entry("rock", Family.ROCK), Map.entry("metal", Family.ROCK), Map.entry("punk", Family.ROCK),
            Map.entry("hardcore", Family.ROCK),
            Map.entry("indie", Family.BAND), Map.entry("alternative", Family.BAND), Map.entry("folk", Family.BAND),
            Map.entry("shoegaze", Family.BAND), Map.entry("band", Family.BAND),
            Map.entry("hiphop", Family.HIPHOP), Map.entry("rap", Family.HIPHOP), Map.entry("trap", Family.HIPHOP),
            Map.entry("edm", Family.EDM), Map.entry("electronic", Family.EDM), Map.entry("house", Family.EDM),
            Map.entry("techno", Family.EDM),
            Map.entry("jazz", Family.JAZZ),
            Map.entry("idol", Family.GENERAL), Map.entry("pop", Family.GENERAL), Map.entry("rnb", Family.GENERAL),
            Map.entry("r&b", Family.GENERAL), Map.entry("ballad", Family.GENERAL), Map.entry("jpop", Family.GENERAL),
            Map.entry("kpop", Family.GENERAL));

    private static final Pattern HIPHOP_TITLE = Pattern.compile("힙합|hip.?hop|rapbeat|랩", Pattern.CASE_INSENSITIVE);
    private static final Pattern ROCK_TITLE = Pattern.compile("[록락]\\s*(페스|fest|밴드)|rock|metal|메탈|punk|펑크",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern EDM_TITLE = Pattern.compile("\\bedm\\b|디제이|\\bdj\\b|일렉트로닉", Pattern.CASE_INSENSITIVE);
    private static final Pattern INDIE_TITLE = Pattern.compile("인디|indie|밴드|\\bband\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern GENERAL_TITLE = Pattern.compile("아이돌|팬미팅|fan ?meet", Pattern.CASE_INSENSITIVE);

    // 록 계열이 이만큼 이상이면 인디·밴드가 아니라 록으로 본다
    private static final double ROCK_SHARE = 0.6;
    private static final int ROCK_MIN_ACTS = 3;

    private FestivalGenre() {
    }

    // artistGenres: 라인업 아티스트들의 genre_primary (모르는 아티스트는 null)
    static String infer(String title, List<String> artistGenres) {
        int[] count = new int[Family.values().length];
        int known = 0;
        for (String genre : artistGenres == null ? List.<String>of() : artistGenres) {
            Family family = genre == null ? null : FAMILY.get(genre.toLowerCase(Locale.ROOT).trim());
            if (family != null) {
                count[family.ordinal()]++;
                known++;
            }
        }
        String text = title == null ? "" : title;
        if (known == 0) {
            return fromTitle(text);
        }

        int rock = count[Family.ROCK.ordinal()];
        int band = rock + count[Family.BAND.ordinal()];
        int hiphop = count[Family.HIPHOP.ordinal()];
        int edm = count[Family.EDM.ordinal()];
        int general = count[Family.GENERAL.ordinal()];
        int jazz = count[Family.JAZZ.ordinal()];
        // 동률이면 힙합 > 밴드 > EDM > 종합 > 재즈 순
        int best = Math.max(Math.max(hiphop, band), Math.max(Math.max(edm, general), jazz));
        if (hiphop == best) {
            return "hiphop";
        }
        if (band == best) {
            boolean manyRock = artistGenres.size() >= ROCK_MIN_ACTS && rock >= ROCK_MIN_ACTS && (double) rock / band >= ROCK_SHARE;
            return manyRock || ROCK_TITLE.matcher(text).find() ? "rock" : "indie_band";
        }
        if (edm == best) {
            return "edm";
        }
        if (general == best) {
            return "general_music";
        }
        return "jazz";
    }

    private static String fromTitle(String title) {
        if (HIPHOP_TITLE.matcher(title).find()) {
            return "hiphop";
        }
        if (ROCK_TITLE.matcher(title).find()) {
            return "rock";
        }
        if (EDM_TITLE.matcher(title).find()) {
            return "edm";
        }
        if (INDIE_TITLE.matcher(title).find()) {
            return "indie_band";
        }
        if (GENERAL_TITLE.matcher(title).find()) {
            return "general_music";
        }
        return null;
    }
}
