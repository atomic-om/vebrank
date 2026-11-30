package com.vebrank.dto.report;

import java.time.Instant;

public record ReportSummaryResponse(
        Long id,
        String domain,
        String label,
        Instant createdAt,
        double domainTrust,
        Long globalRank,
        long estOrganicTraffic,
        int totalKeywords,
        Integer seoScore,
        Integer performanceScore,
        Instant capturedAt,
        double domainTrustDelta,
        long estOrganicTrafficDelta,
        double trafficChangePct,
        int totalKeywordsDelta,
        int seoScoreDelta
) {
}
