package com.vebrank.dto.report;

import com.vebrank.dto.ranking.DomainOverviewResponse;

import java.util.List;
import java.util.Map;

public record DomainCompareResponse(
        List<DomainOverviewResponse> domains,
        List<SharedKeyword> sharedKeywords,
        List<KeywordGap> keywordGaps
) {
    public record SharedKeyword(
            String keyword,
            Map<String, Integer> positionsByDomain,
            Map<String, Long> searchVolumesByDomain
    ) {
    }

    public record KeywordGap(
            String keyword,
            String competitorDomain,
            int competitorPosition,
            long searchVolume,
            long estTraffic
    ) {
    }
}
