package com.vebrank.provider;

import com.vebrank.provider.ProviderProperties.ProviderMode;
import com.vebrank.provider.client.OpenPageRankClient;
import com.vebrank.provider.client.OpenPageRankResult;
import com.vebrank.provider.client.PageSpeedClient;
import com.vebrank.provider.client.PageSpeedResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Primary {@link DomainMetricsProvider} that either delegates directly to
 * {@link MockDomainMetricsProvider} (in {@code mock} mode) or enriches the mock
 * baseline concurrently with live Open PageRank and Google PageSpeed Insights
 * metrics (in {@code hybrid} mode).
 */
@Component
@Primary
public class HybridDomainMetricsProvider implements DomainMetricsProvider {

    private static final Logger log = LoggerFactory.getLogger(HybridDomainMetricsProvider.class);
    private static final Executor DEFAULT_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();

    private final MockDomainMetricsProvider mockProvider;
    private final OpenPageRankClient openPageRankClient;
    private final PageSpeedClient pageSpeedClient;
    private final ProviderProperties properties;
    private final Executor executor;

    @Autowired
    public HybridDomainMetricsProvider(
            MockDomainMetricsProvider mockProvider,
            OpenPageRankClient openPageRankClient,
            PageSpeedClient pageSpeedClient,
            ProviderProperties properties
    ) {
        this(mockProvider, openPageRankClient, pageSpeedClient, properties, DEFAULT_EXECUTOR);
    }

    HybridDomainMetricsProvider(
            MockDomainMetricsProvider mockProvider,
            OpenPageRankClient openPageRankClient,
            PageSpeedClient pageSpeedClient,
            ProviderProperties properties,
            Executor executor
    ) {
        this.mockProvider = mockProvider;
        this.openPageRankClient = openPageRankClient;
        this.pageSpeedClient = pageSpeedClient;
        this.properties = properties;
        this.executor = executor;
    }

    @Override
    public DomainMetricsResult fetchMetrics(String normalizedHost) {
        if (properties.mode() == ProviderMode.MOCK) {
            return mockProvider.fetchMetrics(normalizedHost);
        }

        long timeoutMs = Math.max(1L, properties.timeoutMs());
        CompletableFuture<Optional<OpenPageRankResult>> openPageRankFuture = CompletableFuture
                .supplyAsync(() -> openPageRankClient.fetch(normalizedHost), executor)
                .exceptionally(ex -> Optional.empty())
                .completeOnTimeout(Optional.empty(), timeoutMs, TimeUnit.MILLISECONDS);

        CompletableFuture<Optional<PageSpeedResult>> pageSpeedFuture = CompletableFuture
                .supplyAsync(() -> pageSpeedClient.fetch(normalizedHost), executor)
                .exceptionally(ex -> Optional.empty())
                .completeOnTimeout(Optional.empty(), timeoutMs, TimeUnit.MILLISECONDS);

        DomainMetricsResult baseline = mockProvider.fetchMetrics(normalizedHost);

        Optional<OpenPageRankResult> openPageRank = Optional.empty();
        Optional<PageSpeedResult> pageSpeed = Optional.empty();
        try {
            CompletableFuture.allOf(openPageRankFuture, pageSpeedFuture).get(timeoutMs, TimeUnit.MILLISECONDS);
            openPageRank = extractCompleted(openPageRankFuture);
            pageSpeed = extractCompleted(pageSpeedFuture);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            cancelIfIncomplete(openPageRankFuture, pageSpeedFuture);
        } catch (TimeoutException | ExecutionException ex) {
            cancelIfIncomplete(openPageRankFuture, pageSpeedFuture);
            openPageRank = extractCompleted(openPageRankFuture);
            pageSpeed = extractCompleted(pageSpeedFuture);
        }

        logFallbackIfNeeded(normalizedHost, openPageRank, pageSpeed);

        return mergeMetrics(baseline, openPageRank, pageSpeed);
    }

    private static <T> Optional<T> extractCompleted(CompletableFuture<Optional<T>> future) {
        if (!future.isDone() || future.isCancelled() || future.isCompletedExceptionally()) {
            return Optional.empty();
        }
        try {
            return future.getNow(Optional.empty());
        } catch (CancellationException | CompletionException ex) {
            return Optional.empty();
        }
    }

    private static void cancelIfIncomplete(CompletableFuture<?>... futures) {
        for (CompletableFuture<?> future : futures) {
            if (!future.isDone()) {
                future.cancel(true);
            }
        }
    }

    private DomainMetricsResult mergeMetrics(
            DomainMetricsResult baseline,
            Optional<OpenPageRankResult> openPageRank,
            Optional<PageSpeedResult> pageSpeed
    ) {
        double domainTrust = openPageRank.map(OpenPageRankResult::domainTrust).orElse(baseline.domainTrust());
        long globalRank = openPageRank.map(OpenPageRankResult::globalRank).orElse(baseline.globalRank());
        int seoScore = pageSpeed.map(PageSpeedResult::seoScore).orElse(baseline.seoScore());
        int performanceScore = pageSpeed.map(PageSpeedResult::performanceScore).orElse(baseline.performanceScore());

        return new DomainMetricsResult(
                domainTrust,
                globalRank,
                baseline.estOrganicTraffic(),
                seoScore,
                performanceScore,
                baseline.channels(),
                baseline.countries(),
                baseline.keywords()
        );
    }

    private void logFallbackIfNeeded(
            String normalizedHost,
            Optional<OpenPageRankResult> openPageRank,
            Optional<PageSpeedResult> pageSpeed
    ) {
        boolean oprMissing = openPageRank.isEmpty();
        boolean psiMissing = pageSpeed.isEmpty();
        if (oprMissing && psiMissing) {
            log.warn("Live provider fallback for {}: OpenPageRank and PageSpeed unavailable; using mock baseline", normalizedHost);
        } else if (oprMissing) {
            log.warn("Live provider fallback for {}: OpenPageRank unavailable; using mock domainTrust/globalRank", normalizedHost);
        } else if (psiMissing) {
            log.warn("Live provider fallback for {}: PageSpeed unavailable; using mock seoScore/performanceScore", normalizedHost);
        }
    }
}
