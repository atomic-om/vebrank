package com.vebrank.provider;

import java.util.List;

public record DomainMetricsResult(
        double domainTrust,
        long globalRank,
        long estOrganicTraffic,
        int seoScore,
        int performanceScore,
        List<ChannelMetric> channels,
        List<CountryMetric> countries,
        List<KeywordMetric> keywords
) {
    public record ChannelMetric(String channel, double percentage) {
    }

    public record CountryMetric(String country, double percentage) {
    }

    public record KeywordMetric(
            String keyword,
            int position,
            long searchVolume,
            long estTraffic,
            String rankingUrl
    ) {
    }
}
