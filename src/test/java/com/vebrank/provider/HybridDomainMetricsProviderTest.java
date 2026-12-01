package com.vebrank.provider;

import com.vebrank.provider.ProviderProperties.OpenPageRankProperties;
import com.vebrank.provider.ProviderProperties.PageSpeedProperties;
import com.vebrank.provider.ProviderProperties.ProviderMode;
import com.vebrank.provider.client.OpenPageRankClient;
import com.vebrank.provider.client.OpenPageRankResult;
import com.vebrank.provider.client.PageSpeedClient;
import com.vebrank.provider.client.PageSpeedResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HybridDomainMetricsProviderTest {

    private static final String HOST = "stripe.com";

    private final MockDomainMetricsProvider mockProvider = new MockDomainMetricsProvider();

    @Mock
    private OpenPageRankClient openPageRankClient;

    @Mock
    private PageSpeedClient pageSpeedClient;

    @Test
    void fetchMetrics_hybridBothSucceed_overridesLiveFieldsAndPreservesKeywordsAndSources() {
        ProviderProperties properties = hybridProperties(2_000L);
        HybridDomainMetricsProvider provider = new HybridDomainMetricsProvider(
                mockProvider, openPageRankClient, pageSpeedClient, properties
        );
        DomainMetricsResult baseline = mockProvider.fetchMetrics(HOST);

        when(openPageRankClient.fetch(HOST)).thenReturn(Optional.of(new OpenPageRankResult(9.2, 42L)));
        when(pageSpeedClient.fetch(HOST)).thenReturn(Optional.of(new PageSpeedResult(96, 88)));

        DomainMetricsResult result = provider.fetchMetrics(HOST);

        assertEquals(9.2, result.domainTrust());
        assertEquals(42L, result.globalRank());
        assertEquals(96, result.seoScore());
        assertEquals(88, result.performanceScore());
        assertEquals(baseline.estOrganicTraffic(), result.estOrganicTraffic());
        assertEquals(baseline.channels(), result.channels());
        assertEquals(baseline.countries(), result.countries());
        assertEquals(baseline.keywords(), result.keywords());
    }

    @Test
    void fetchMetrics_hybridRunsClientsInParallel() throws Exception {
        ProviderProperties properties = hybridProperties(1_000L);
        HybridDomainMetricsProvider provider = new HybridDomainMetricsProvider(
                mockProvider, openPageRankClient, pageSpeedClient, properties
        );
        CountDownLatch bothStarted = new CountDownLatch(2);

        when(openPageRankClient.fetch(HOST)).thenAnswer(inv -> {
            bothStarted.countDown();
            assertTrue(bothStarted.await(500, TimeUnit.MILLISECONDS), "Clients did not start concurrently");
            return Optional.of(new OpenPageRankResult(8.5, 100L));
        });
        when(pageSpeedClient.fetch(HOST)).thenAnswer(inv -> {
            bothStarted.countDown();
            assertTrue(bothStarted.await(500, TimeUnit.MILLISECONDS), "Clients did not start concurrently");
            return Optional.of(new PageSpeedResult(91, 84));
        });

        DomainMetricsResult result = provider.fetchMetrics(HOST);

        assertEquals(8.5, result.domainTrust());
        assertEquals(91, result.seoScore());
    }

    @Test
    void fetchMetrics_pageSpeedTimesOutOpenPageRankSucceeds_mergesPartialLiveWithMockFallback() {
        ProviderProperties properties = hybridProperties(150L);
        HybridDomainMetricsProvider provider = new HybridDomainMetricsProvider(
                mockProvider, openPageRankClient, pageSpeedClient, properties
        );
        DomainMetricsResult baseline = mockProvider.fetchMetrics(HOST);

        when(openPageRankClient.fetch(HOST)).thenReturn(Optional.of(new OpenPageRankResult(8.9, 150L)));
        when(pageSpeedClient.fetch(HOST)).thenAnswer(inv -> {
            Thread.sleep(2_000L);
            return Optional.of(new PageSpeedResult(99, 99));
        });

        long startNanos = System.nanoTime();
        DomainMetricsResult result = provider.fetchMetrics(HOST);
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

        assertTrue(elapsedMs < 1_000L, "Expected timeout bound around 150ms, took " + elapsedMs + "ms");
        assertEquals(8.9, result.domainTrust());
        assertEquals(150L, result.globalRank());
        assertEquals(baseline.seoScore(), result.seoScore());
        assertEquals(baseline.performanceScore(), result.performanceScore());
        assertEquals(baseline.channels(), result.channels());
        assertEquals(baseline.countries(), result.countries());
        assertEquals(baseline.keywords(), result.keywords());
    }

    @Test
    void fetchMetrics_openPageRankFailsPageSpeedSucceeds_mergesPartialLiveWithMockFallback() {
        ProviderProperties properties = hybridProperties(2_000L);
        HybridDomainMetricsProvider provider = new HybridDomainMetricsProvider(
                mockProvider, openPageRankClient, pageSpeedClient, properties
        );
        DomainMetricsResult baseline = mockProvider.fetchMetrics(HOST);

        when(openPageRankClient.fetch(HOST)).thenReturn(Optional.empty());
        when(pageSpeedClient.fetch(HOST)).thenReturn(Optional.of(new PageSpeedResult(94, 79)));

        DomainMetricsResult result = provider.fetchMetrics(HOST);

        assertEquals(baseline.domainTrust(), result.domainTrust());
        assertEquals(baseline.globalRank(), result.globalRank());
        assertEquals(94, result.seoScore());
        assertEquals(79, result.performanceScore());
        assertEquals(baseline.keywords(), result.keywords());
    }

    @Test
    void fetchMetrics_bothFail_returnsFullMockBaselineWithoutThrowing() {
        ProviderProperties properties = hybridProperties(2_000L);
        HybridDomainMetricsProvider provider = new HybridDomainMetricsProvider(
                mockProvider, openPageRankClient, pageSpeedClient, properties
        );
        DomainMetricsResult baseline = mockProvider.fetchMetrics(HOST);

        when(openPageRankClient.fetch(HOST)).thenReturn(Optional.empty());
        when(pageSpeedClient.fetch(HOST)).thenThrow(new RuntimeException("Simulated client failure"));

        DomainMetricsResult result = assertDoesNotThrow(() -> provider.fetchMetrics(HOST));

        assertEquals(baseline, result);
    }

    @Test
    void fetchMetrics_mockMode_delegatesDirectlyWithoutCallingLiveClients() {
        ProviderProperties properties = new ProviderProperties(
                ProviderMode.MOCK,
                new OpenPageRankProperties("opr-key", ProviderProperties.DEFAULT_OPEN_PAGERANK_BASE_URL),
                new PageSpeedProperties("psi-key", ProviderProperties.DEFAULT_PAGESPEED_BASE_URL),
                2_000L
        );
        HybridDomainMetricsProvider provider = new HybridDomainMetricsProvider(
                mockProvider, openPageRankClient, pageSpeedClient, properties
        );
        DomainMetricsResult baseline = mockProvider.fetchMetrics(HOST);

        DomainMetricsResult result = provider.fetchMetrics(HOST);

        assertEquals(baseline, result);
        verifyNoInteractions(openPageRankClient, pageSpeedClient);
    }

    @Test
    void fetchMetrics_interruptedThread_restoresInterruptFlagAndFallsBackToMock() {
        ProviderProperties properties = hybridProperties(2_000L);
        HybridDomainMetricsProvider provider = new HybridDomainMetricsProvider(
                mockProvider, openPageRankClient, pageSpeedClient, properties
        );
        DomainMetricsResult baseline = mockProvider.fetchMetrics(HOST);

        lenient().when(openPageRankClient.fetch(HOST)).thenAnswer(inv -> {
            Thread.sleep(500L);
            return Optional.of(new OpenPageRankResult(9.0, 10L));
        });
        lenient().when(pageSpeedClient.fetch(HOST)).thenAnswer(inv -> {
            Thread.sleep(500L);
            return Optional.of(new PageSpeedResult(95, 90));
        });

        Thread.currentThread().interrupt();
        try {
            DomainMetricsResult result = assertDoesNotThrow(() -> provider.fetchMetrics(HOST));

            assertTrue(Thread.currentThread().isInterrupted(), "Expected interrupt flag to be restored");
            assertEquals(baseline, result);
        } finally {
            // Clear interrupt flag so test runner thread remains clean for subsequent tests
            Thread.interrupted();
        }
    }

    private ProviderProperties hybridProperties(long timeoutMs) {
        return new ProviderProperties(
                ProviderMode.HYBRID,
                new OpenPageRankProperties("opr-key", ProviderProperties.DEFAULT_OPEN_PAGERANK_BASE_URL),
                new PageSpeedProperties("psi-key", ProviderProperties.DEFAULT_PAGESPEED_BASE_URL),
                timeoutMs
        );
    }
}
