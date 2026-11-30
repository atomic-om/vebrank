package com.vebrank.provider;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MockDomainMetricsProviderTest {

    private final MockDomainMetricsProvider provider = new MockDomainMetricsProvider();

    @Test
    void fetchMetrics_isDeterministicForSameHost() {
        DomainMetricsResult first = provider.fetchMetrics("stripe.com");
        DomainMetricsResult second = provider.fetchMetrics("stripe.com");

        assertEquals(first, second);
    }

    @Test
    void fetchMetrics_returnsValidRangesAnd100PercentTotals() {
        DomainMetricsResult result = provider.fetchMetrics("stripe.com");

        assertTrue(result.domainTrust() >= 0.0 && result.domainTrust() <= 10.0);
        assertTrue(result.globalRank() > 0);
        assertTrue(result.estOrganicTraffic() > 0);
        assertTrue(result.seoScore() >= 0 && result.seoScore() <= 100);
        assertTrue(result.performanceScore() >= 0 && result.performanceScore() <= 100);
        assertTrue(result.keywords().size() >= 30 && result.keywords().size() <= 50);

        double channelSum = result.channels().stream()
                .mapToDouble(DomainMetricsResult.ChannelMetric::percentage)
                .sum();
        assertEquals(100.0, channelSum, 0.01);

        double countrySum = result.countries().stream()
                .mapToDouble(DomainMetricsResult.CountryMetric::percentage)
                .sum();
        assertEquals(100.0, countrySum, 0.01);

        for (DomainMetricsResult.KeywordMetric kw : result.keywords()) {
            assertTrue(kw.position() >= 1 && kw.position() <= 100);
            assertTrue(kw.searchVolume() > 0);
            assertTrue(kw.estTraffic() > 0);
            assertTrue(kw.rankingUrl().startsWith("https://stripe.com"));
        }
    }
}
