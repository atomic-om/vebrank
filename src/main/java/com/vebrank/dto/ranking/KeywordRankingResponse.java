package com.vebrank.dto.ranking;

import com.vebrank.entity.KeywordRanking;

public record KeywordRankingResponse(
        Long id,
        String keyword,
        int position,
        long searchVolume,
        long estTraffic,
        String rankingUrl
) {
    public static KeywordRankingResponse from(KeywordRanking entity) {
        return new KeywordRankingResponse(
                entity.getId(),
                entity.getKeyword(),
                entity.getPosition(),
                entity.getSearchVolume(),
                entity.getEstTraffic(),
                entity.getRankingUrl()
        );
    }
}
