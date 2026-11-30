package com.vebrank.dto.ranking;

import com.vebrank.entity.DomainSnapshot;

import java.time.Instant;

public record DomainOverviewResponse(
        String domain,
        double domainTrust,
        Long globalRank,
        long estOrganicTraffic,
        int totalKeywords,
        Integer seoScore,
        Integer performanceScore,
        Instant capturedAt,
        boolean cached
) {
    public static DomainOverviewResponse from(DomainSnapshot snapshot, String normalizedHost, boolean cached) {
        return new DomainOverviewResponse(
                normalizedHost,
                snapshot.getDomainTrust(),
                snapshot.getGlobalRank(),
                snapshot.getEstOrganicTraffic(),
                snapshot.getTotalKeywords(),
                snapshot.getSeoScore(),
                snapshot.getPerformanceScore(),
                snapshot.getCapturedAt(),
                cached
        );
    }
}
