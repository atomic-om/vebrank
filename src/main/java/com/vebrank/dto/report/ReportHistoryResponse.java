package com.vebrank.dto.report;

import com.vebrank.entity.DomainSnapshot;

import java.time.Instant;
import java.util.List;

public record ReportHistoryResponse(
        Long reportId,
        String domain,
        String label,
        List<HistoryPoint> history
) {
    public record HistoryPoint(
            Instant capturedAt,
            double domainTrust,
            Long globalRank,
            long estOrganicTraffic,
            int totalKeywords,
            Integer seoScore,
            Integer performanceScore
    ) {
        public static HistoryPoint from(DomainSnapshot snapshot) {
            return new HistoryPoint(
                    snapshot.getCapturedAt(),
                    snapshot.getDomainTrust(),
                    snapshot.getGlobalRank(),
                    snapshot.getEstOrganicTraffic(),
                    snapshot.getTotalKeywords(),
                    snapshot.getSeoScore(),
                    snapshot.getPerformanceScore()
            );
        }
    }
}
