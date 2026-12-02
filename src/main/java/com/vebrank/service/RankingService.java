package com.vebrank.service;

import com.vebrank.dto.ranking.DomainOverviewResponse;
import com.vebrank.dto.ranking.KeywordRankingResponse;
import com.vebrank.dto.ranking.TrafficSourcesResponse;
import com.vebrank.dto.ranking.TrafficSourcesResponse.ChannelShare;
import com.vebrank.dto.ranking.TrafficSourcesResponse.CountryShare;
import com.vebrank.entity.Domain;
import com.vebrank.entity.DomainSnapshot;
import com.vebrank.entity.KeywordRanking;
import com.vebrank.exception.BadRequestException;
import com.vebrank.exception.ResourceNotFoundException;
import com.vebrank.provider.DomainMetricsProvider;
import com.vebrank.provider.DomainMetricsResult;
import com.vebrank.provider.DomainMetricsResult.ChannelMetric;
import com.vebrank.provider.DomainMetricsResult.CountryMetric;
import com.vebrank.provider.DomainMetricsResult.KeywordMetric;
import com.vebrank.repository.DomainRepository;
import com.vebrank.repository.DomainSnapshotRepository;
import com.vebrank.repository.KeywordRankingRepository;
import com.vebrank.util.DomainNormalizer;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
public class RankingService {

    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_KEYWORD_SORT_FIELDS = Set.of(
            "id", "keyword", "position", "searchVolume", "estTraffic", "rankingUrl"
    );

    private final DomainRepository domainRepository;
    private final DomainSnapshotRepository domainSnapshotRepository;
    private final KeywordRankingRepository keywordRankingRepository;
    private final DomainMetricsProvider domainMetricsProvider;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate txTemplate;
    private final TransactionTemplate requiresNewTxTemplate;

    public RankingService(
            DomainRepository domainRepository,
            DomainSnapshotRepository domainSnapshotRepository,
            KeywordRankingRepository keywordRankingRepository,
            DomainMetricsProvider domainMetricsProvider,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.domainRepository = domainRepository;
        this.domainSnapshotRepository = domainSnapshotRepository;
        this.keywordRankingRepository = keywordRankingRepository;
        this.domainMetricsProvider = domainMetricsProvider;
        this.objectMapper = objectMapper;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTxTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public DomainOverviewResponse analyze(String rawDomain) {
        String normalizedHost = DomainNormalizer.normalize(rawDomain);
        Domain domain = findOrCreateDomain(normalizedHost);

        Instant cutoff = Instant.now().minus(CACHE_TTL);
        Optional<DomainSnapshot> cachedSnapshot = domainSnapshotRepository
                .findTopByDomainIdAndCapturedAtAfterOrderByCapturedAtDesc(domain.getId(), cutoff);

        if (cachedSnapshot.isPresent()) {
            return DomainOverviewResponse.from(cachedSnapshot.get(), normalizedHost, true);
        }

        return captureAndPersistSnapshot(domain, normalizedHost);
    }

    public DomainOverviewResponse forceRefresh(String normalizedHost) {
        String normalized = DomainNormalizer.normalize(normalizedHost);
        Domain domain = findOrCreateDomain(normalized);
        return captureAndPersistSnapshot(domain, normalized);
    }

    private DomainOverviewResponse captureAndPersistSnapshot(Domain domain, String normalizedHost) {
        DomainMetricsResult metrics = Objects.requireNonNull(
                domainMetricsProvider.fetchMetrics(normalizedHost),
                "Domain metrics result must not be null"
        );
        List<KeywordMetric> keywordMetrics = metrics.keywords() != null ? metrics.keywords() : List.of();
        String trafficSourcesJson = serializeTrafficSources(metrics);

        DomainSnapshot savedSnapshot = txTemplate.execute(status -> {
            Domain managedDomain = domainRepository.getReferenceById(domain.getId());
            DomainSnapshot snapshot = DomainSnapshot.builder()
                    .domain(managedDomain)
                    .domainTrust(metrics.domainTrust())
                    .globalRank(metrics.globalRank())
                    .estOrganicTraffic(metrics.estOrganicTraffic())
                    .totalKeywords(keywordMetrics.size())
                    .seoScore(metrics.seoScore())
                    .performanceScore(metrics.performanceScore())
                    .trafficSourcesJson(trafficSourcesJson)
                    .build();

            DomainSnapshot persistedSnapshot = domainSnapshotRepository.saveAndFlush(snapshot);

            List<KeywordRanking> rankings = keywordMetrics.stream()
                    .map(kw -> KeywordRanking.builder()
                            .snapshot(persistedSnapshot)
                            .keyword(kw.keyword())
                            .position(kw.position())
                            .searchVolume(kw.searchVolume())
                            .estTraffic(kw.estTraffic())
                            .rankingUrl(kw.rankingUrl())
                            .build())
                    .toList();

            keywordRankingRepository.saveAll(rankings);
            return persistedSnapshot;
        });

        return DomainOverviewResponse.from(Objects.requireNonNull(savedSnapshot), normalizedHost, false);
    }

    @Transactional(readOnly = true)
    public Page<KeywordRankingResponse> getKeywords(String rawDomain, int minPos, int maxPos, Pageable pageable) {
        String normalizedHost = DomainNormalizer.normalize(rawDomain);
        if (minPos < 1 || minPos > maxPos) {
            throw new BadRequestException("Position range must satisfy minPos >= 1 and minPos <= maxPos");
        }
        validateSortFields(pageable.getSort());
        Pageable boundedPageable = capPageSize(pageable);

        DomainSnapshot snapshot = fetchLatestSnapshot(normalizedHost);
        return keywordRankingRepository
                .findBySnapshotIdAndPositionBetween(snapshot.getId(), minPos, maxPos, boundedPageable)
                .map(KeywordRankingResponse::from);
    }

    private Pageable capPageSize(Pageable pageable) {
        if (pageable.isPaged() && pageable.getPageSize() > MAX_PAGE_SIZE) {
            return PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort());
        }
        return pageable;
    }

    private void validateSortFields(Sort sort) {
        for (Sort.Order order : sort) {
            if (!ALLOWED_KEYWORD_SORT_FIELDS.contains(order.getProperty())) {
                throw new BadRequestException("Invalid sort property: " + order.getProperty());
            }
        }
    }

    @Transactional(readOnly = true)
    public TrafficSourcesResponse getSources(String rawDomain) {
        String normalizedHost = DomainNormalizer.normalize(rawDomain);
        DomainSnapshot snapshot = fetchLatestSnapshot(normalizedHost);
        TrafficSourcesPayload payload = deserializeTrafficSources(snapshot.getTrafficSourcesJson());

        return new TrafficSourcesResponse(
                normalizedHost,
                snapshot.getCapturedAt(),
                payload.channels(),
                payload.countries()
        );
    }

    private Domain findOrCreateDomain(String normalizedHost) {
        Optional<Domain> existing = domainRepository.findByNormalizedHost(normalizedHost);
        if (existing.isPresent()) {
            return existing.get();
        }

        try {
            return requiresNewTxTemplate.execute(status ->
                    domainRepository.saveAndFlush(Domain.builder().normalizedHost(normalizedHost).build())
            );
        } catch (DataIntegrityViolationException ex) {
            return domainRepository.findByNormalizedHost(normalizedHost)
                    .orElseThrow(() -> ex);
        }
    }

    private DomainSnapshot fetchLatestSnapshot(String normalizedHost) {
        Domain domain = domainRepository.findByNormalizedHost(normalizedHost)
                .orElseThrow(() -> new ResourceNotFoundException("No ranking data found for domain: " + normalizedHost));

        return domainSnapshotRepository.findTopByDomainIdOrderByCapturedAtDesc(domain.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No ranking snapshots found for domain: " + normalizedHost));
    }

    private String serializeTrafficSources(DomainMetricsResult metrics) {
        List<ChannelMetric> channelMetrics = metrics.channels() != null ? metrics.channels() : List.of();
        List<CountryMetric> countryMetrics = metrics.countries() != null ? metrics.countries() : List.of();

        List<ChannelShare> channels = channelMetrics.stream()
                .map(c -> new ChannelShare(c.channel(), c.percentage()))
                .toList();
        List<CountryShare> countries = countryMetrics.stream()
                .map(c -> new CountryShare(c.country(), c.percentage()))
                .toList();

        try {
            return objectMapper.writeValueAsString(new TrafficSourcesPayload(channels, countries));
        } catch (JacksonException ex) {
            throw new IllegalStateException("Failed to serialize traffic sources", ex);
        }
    }

    private TrafficSourcesPayload deserializeTrafficSources(String json) {
        if (json == null || json.isBlank()) {
            return new TrafficSourcesPayload(List.of(), List.of());
        }
        try {
            TrafficSourcesPayload payload = objectMapper.readValue(json, TrafficSourcesPayload.class);
            if (payload == null) {
                return new TrafficSourcesPayload(List.of(), List.of());
            }
            return new TrafficSourcesPayload(
                    payload.channels() != null ? payload.channels() : List.of(),
                    payload.countries() != null ? payload.countries() : List.of()
            );
        } catch (JacksonException ex) {
            throw new IllegalStateException("Failed to deserialize traffic sources", ex);
        }
    }

    private record TrafficSourcesPayload(List<ChannelShare> channels, List<CountryShare> countries) {
    }
}
