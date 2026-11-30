package com.vebrank.service;

import com.vebrank.dto.ranking.DomainOverviewResponse;
import com.vebrank.dto.report.*;
import com.vebrank.dto.report.DomainCompareResponse.KeywordGap;
import com.vebrank.dto.report.DomainCompareResponse.SharedKeyword;
import com.vebrank.dto.report.ReportHistoryResponse.HistoryPoint;
import com.vebrank.entity.Domain;
import com.vebrank.entity.DomainSnapshot;
import com.vebrank.entity.KeywordRanking;
import com.vebrank.entity.Report;
import com.vebrank.entity.User;
import com.vebrank.exception.BadRequestException;
import com.vebrank.exception.DuplicateResourceException;
import com.vebrank.exception.ResourceNotFoundException;
import com.vebrank.repository.*;
import com.vebrank.util.DomainNormalizer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ReportService {

    private static final int MIN_HISTORY_DAYS = 7;
    private static final int MAX_HISTORY_DAYS = 365;
    private static final int[] BACKFILL_DAYS_AGO = {90, 60, 30};
    private static final int MAX_KEYWORD_GAPS = 20;
    private static final int TOP_COMPETITOR_POSITION = 20;

    private final ReportRepository reportRepository;
    private final DomainRepository domainRepository;
    private final DomainSnapshotRepository domainSnapshotRepository;
    private final KeywordRankingRepository keywordRankingRepository;
    private final UserRepository userRepository;
    private final RankingService rankingService;
    private final TransactionTemplate txTemplate;
    private final TransactionTemplate readOnlyTxTemplate;

    public ReportService(
            ReportRepository reportRepository,
            DomainRepository domainRepository,
            DomainSnapshotRepository domainSnapshotRepository,
            KeywordRankingRepository keywordRankingRepository,
            UserRepository userRepository,
            RankingService rankingService,
            PlatformTransactionManager transactionManager
    ) {
        this.reportRepository = reportRepository;
        this.domainRepository = domainRepository;
        this.domainSnapshotRepository = domainSnapshotRepository;
        this.keywordRankingRepository = keywordRankingRepository;
        this.userRepository = userRepository;
        this.rankingService = rankingService;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTxTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTxTemplate.setReadOnly(true);
    }

    public ReportSummaryResponse createReport(CreateReportRequest request, User user) {
        String normalizedHost = DomainNormalizer.normalize(request.domain());
        String normalizedLabel = normalizeLabel(request.label());

        domainRepository.findByNormalizedHost(normalizedHost).ifPresent(existingDomain -> {
            if (reportRepository.existsByUserIdAndDomainId(user.getId(), existingDomain.getId())) {
                throw new DuplicateResourceException("You are already tracking domain: " + normalizedHost);
            }
        });

        rankingService.analyze(normalizedHost);

        return Objects.requireNonNull(txTemplate.execute(status -> {
            Domain domain = domainRepository.findByNormalizedHost(normalizedHost)
                    .orElseThrow(() -> new ResourceNotFoundException("Domain not found: " + normalizedHost));

            if (reportRepository.existsByUserIdAndDomainId(user.getId(), domain.getId())) {
                throw new DuplicateResourceException("You are already tracking domain: " + normalizedHost);
            }

            User managedUser = userRepository.getReferenceById(user.getId());
            Report report = Report.builder()
                    .user(managedUser)
                    .domain(domain)
                    .label(normalizedLabel)
                    .build();
            Report savedReport = reportRepository.saveAndFlush(report);

            backfillHistoricalSnapshotsIfNeeded(domain);

            List<DomainSnapshot> latestTwo = domainSnapshotRepository
                    .findTop2ByDomainIdOrderByCapturedAtDesc(domain.getId());
            return buildSummary(savedReport, normalizedHost, latestTwo);
        }));
    }

    @Transactional(readOnly = true)
    public List<ReportSummaryResponse> listReports(User user) {
        List<Report> reports = reportRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId());
        if (reports.isEmpty()) {
            return List.of();
        }

        List<Long> domainIds = reports.stream()
                .map(report -> report.getDomain().getId())
                .distinct()
                .toList();

        Map<Long, List<DomainSnapshot>> snapshotsByDomain = new HashMap<>();
        for (DomainSnapshot snapshot : domainSnapshotRepository.findAllByDomainIdInOrderByCapturedAtDesc(domainIds)) {
            Long domainId = snapshot.getDomain().getId();
            List<DomainSnapshot> list = snapshotsByDomain.computeIfAbsent(domainId, k -> new ArrayList<>(2));
            if (list.size() < 2) {
                list.add(snapshot);
            }
        }

        return reports.stream()
                .map(report -> buildSummary(
                        report,
                        report.getDomain().getNormalizedHost(),
                        snapshotsByDomain.getOrDefault(report.getDomain().getId(), List.of())
                ))
                .toList();
    }

    @Transactional
    public void deleteReport(Long reportId, User user) {
        Report report = fetchOwnedReport(reportId, user.getId());
        reportRepository.delete(report);
    }

    public ReportSummaryResponse refreshReport(Long reportId, User user) {
        Report report = Objects.requireNonNull(readOnlyTxTemplate.execute(
                status -> fetchOwnedReport(reportId, user.getId())
        ));
        String normalizedHost = report.getDomain().getNormalizedHost();

        rankingService.forceRefresh(normalizedHost);

        List<DomainSnapshot> latestTwo = domainSnapshotRepository
                .findTop2ByDomainIdOrderByCapturedAtDesc(report.getDomain().getId());
        return buildSummary(report, normalizedHost, latestTwo);
    }

    @Transactional(readOnly = true)
    public ReportHistoryResponse getHistory(Long reportId, int days, User user) {
        if (days < MIN_HISTORY_DAYS || days > MAX_HISTORY_DAYS) {
            throw new BadRequestException("Days must be between " + MIN_HISTORY_DAYS + " and " + MAX_HISTORY_DAYS);
        }

        Report report = fetchOwnedReport(reportId, user.getId());
        Instant cutoff = Instant.now().minus(days, ChronoUnit.DAYS).minus(5, ChronoUnit.MINUTES);

        List<HistoryPoint> points = domainSnapshotRepository
                .findByDomainIdAndCapturedAtAfterOrderByCapturedAtAsc(report.getDomain().getId(), cutoff)
                .stream()
                .map(HistoryPoint::from)
                .toList();

        return new ReportHistoryResponse(
                report.getId(),
                report.getDomain().getNormalizedHost(),
                report.getLabel(),
                points
        );
    }

    public DomainCompareResponse compareDomains(CompareDomainsRequest request) {
        Set<String> uniqueHosts = new LinkedHashSet<>();
        for (String raw : request.domains()) {
            String normalized = DomainNormalizer.normalize(raw);
            if (!uniqueHosts.add(normalized)) {
                throw new BadRequestException("Duplicate domain in comparison: " + normalized);
            }
        }

        if (uniqueHosts.size() < 2 || uniqueHosts.size() > 3) {
            throw new BadRequestException("Compare requires between 2 and 3 unique valid domains");
        }

        List<String> orderedHosts = new ArrayList<>(uniqueHosts);
        List<DomainOverviewResponse> overviews = new ArrayList<>(orderedHosts.size());
        for (String host : orderedHosts) {
            overviews.add(rankingService.analyze(host));
        }

        return Objects.requireNonNull(readOnlyTxTemplate.execute(status -> buildComparison(orderedHosts, overviews)));
    }

    private DomainCompareResponse buildComparison(List<String> orderedHosts, List<DomainOverviewResponse> overviews) {
        Map<String, Long> snapshotIdsByHost = new LinkedHashMap<>();
        List<Long> snapshotIds = new ArrayList<>(orderedHosts.size());

        for (String host : orderedHosts) {
            Domain domain = domainRepository.findByNormalizedHost(host)
                    .orElseThrow(() -> new ResourceNotFoundException("Domain not found: " + host));
            DomainSnapshot snapshot = domainSnapshotRepository.findTopByDomainIdOrderByCapturedAtDesc(domain.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Snapshot not found for domain: " + host));
            snapshotIdsByHost.put(host, snapshot.getId());
            snapshotIds.add(snapshot.getId());
        }

        Map<Long, Map<String, KeywordRanking>> keywordsBySnapshotId = new HashMap<>();
        for (Long snapshotId : snapshotIds) {
            keywordsBySnapshotId.put(snapshotId, new LinkedHashMap<>());
        }
        for (KeywordRanking ranking : keywordRankingRepository.findBySnapshotIdIn(snapshotIds)) {
            Long snapshotId = ranking.getSnapshot().getId();
            String key = ranking.getKeyword().toLowerCase(Locale.ROOT);
            keywordsBySnapshotId.get(snapshotId).merge(
                    key,
                    ranking,
                    (existing, candidate) -> candidate.getPosition() < existing.getPosition() ? candidate : existing
            );
        }

        String primaryHost = orderedHosts.get(0);
        Map<String, KeywordRanking> primaryKeywords = keywordsBySnapshotId.get(snapshotIdsByHost.get(primaryHost));

        List<SharedKeyword> sharedKeywords = findSharedKeywords(orderedHosts, snapshotIdsByHost, keywordsBySnapshotId, primaryKeywords);
        List<KeywordGap> keywordGaps = findKeywordGaps(orderedHosts, snapshotIdsByHost, keywordsBySnapshotId, primaryKeywords);

        return new DomainCompareResponse(overviews, sharedKeywords, keywordGaps);
    }

    private List<SharedKeyword> findSharedKeywords(
            List<String> orderedHosts,
            Map<String, Long> snapshotIdsByHost,
            Map<Long, Map<String, KeywordRanking>> keywordsBySnapshotId,
            Map<String, KeywordRanking> primaryKeywords
    ) {
        List<SharedKeyword> shared = new ArrayList<>();

        for (Map.Entry<String, KeywordRanking> entry : primaryKeywords.entrySet()) {
            String key = entry.getKey();
            boolean presentInAll = true;
            Map<String, Integer> positions = new LinkedHashMap<>();
            Map<String, Long> volumes = new LinkedHashMap<>();

            for (String host : orderedHosts) {
                KeywordRanking match = keywordsBySnapshotId.get(snapshotIdsByHost.get(host)).get(key);
                if (match == null) {
                    presentInAll = false;
                    break;
                }
                positions.put(host, match.getPosition());
                volumes.put(host, match.getSearchVolume());
            }

            if (presentInAll) {
                shared.add(new SharedKeyword(entry.getValue().getKeyword(), positions, volumes));
            }
        }

        shared.sort(Comparator
                .comparingInt((SharedKeyword kw) -> kw.positionsByDomain().get(orderedHosts.get(0)))
                .thenComparing(
                        (SharedKeyword kw) -> kw.searchVolumesByDomain().get(orderedHosts.get(0)),
                        Comparator.reverseOrder()
                ));
        return shared;
    }

    private List<KeywordGap> findKeywordGaps(
            List<String> orderedHosts,
            Map<String, Long> snapshotIdsByHost,
            Map<Long, Map<String, KeywordRanking>> keywordsBySnapshotId,
            Map<String, KeywordRanking> primaryKeywords
    ) {
        Map<String, KeywordGap> bestGapByKeyword = new LinkedHashMap<>();

        for (int i = 1; i < orderedHosts.size(); i++) {
            String competitorHost = orderedHosts.get(i);
            Map<String, KeywordRanking> competitorKeywords = keywordsBySnapshotId.get(snapshotIdsByHost.get(competitorHost));

            for (Map.Entry<String, KeywordRanking> entry : competitorKeywords.entrySet()) {
                String key = entry.getKey();
                KeywordRanking candidate = entry.getValue();

                if (primaryKeywords.containsKey(key) || candidate.getPosition() > TOP_COMPETITOR_POSITION) {
                    continue;
                }

                KeywordGap existingGap = bestGapByKeyword.get(key);
                if (existingGap == null || candidate.getPosition() < existingGap.competitorPosition()) {
                    bestGapByKeyword.put(key, new KeywordGap(
                            candidate.getKeyword(),
                            competitorHost,
                            candidate.getPosition(),
                            candidate.getSearchVolume(),
                            candidate.getEstTraffic()
                    ));
                }
            }
        }

        return bestGapByKeyword.values().stream()
                .sorted(Comparator
                        .comparingInt(KeywordGap::competitorPosition)
                        .thenComparing(KeywordGap::searchVolume, Comparator.reverseOrder()))
                .limit(MAX_KEYWORD_GAPS)
                .toList();
    }

    private void backfillHistoricalSnapshotsIfNeeded(Domain domain) {
        if (domainSnapshotRepository.countByDomainId(domain.getId()) >= 2) {
            return;
        }

        DomainSnapshot baseline = domainSnapshotRepository.findTopByDomainIdOrderByCapturedAtDesc(domain.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Baseline snapshot missing for domain: " + domain.getNormalizedHost()));

        Random random = new Random(seedFromHost(domain.getNormalizedHost() + ":history"));
        Instant now = Instant.now();
        List<DomainSnapshot> historicalSnapshots = new ArrayList<>(BACKFILL_DAYS_AGO.length);

        for (int i = 0; i < BACKFILL_DAYS_AGO.length; i++) {
            int daysAgo = BACKFILL_DAYS_AGO[i];
            int stepFromOldest = i; // 0 (90d), 1 (60d), 2 (30d)

            double trustDrift = -0.3 + stepFromOldest * 0.1 + (random.nextDouble() * 0.2 - 0.1);
            double domainTrust = clampAndRound(baseline.getDomainTrust() + trustDrift, 0.0, 10.0);

            double trafficFactor = 0.84 + stepFromOldest * 0.05 + (random.nextDouble() * 0.06 - 0.03);
            long estOrganicTraffic = Math.max(100L, Math.round(baseline.getEstOrganicTraffic() * trafficFactor));

            double keywordFactor = 0.85 + stepFromOldest * 0.04 + (random.nextDouble() * 0.06 - 0.03);
            int totalKeywords = Math.max(1, (int) Math.round(baseline.getTotalKeywords() * keywordFactor));

            Integer seoScore = baseline.getSeoScore() != null
                    ? clampInt(baseline.getSeoScore() - (2 - stepFromOldest) + random.nextInt(3) - 1, 0, 100)
                    : null;

            Integer performanceScore = baseline.getPerformanceScore() != null
                    ? clampInt(baseline.getPerformanceScore() + random.nextInt(5) - 2, 0, 100)
                    : null;

            Long globalRank = baseline.getGlobalRank() != null
                    ? Math.max(1L, Math.round(baseline.getGlobalRank() * (1.09 - stepFromOldest * 0.03)))
                    : null;

            historicalSnapshots.add(DomainSnapshot.builder()
                    .domain(domain)
                    .capturedAt(now.minus(daysAgo, ChronoUnit.DAYS))
                    .domainTrust(domainTrust)
                    .globalRank(globalRank)
                    .estOrganicTraffic(estOrganicTraffic)
                    .totalKeywords(totalKeywords)
                    .seoScore(seoScore)
                    .performanceScore(performanceScore)
                    .trafficSourcesJson(baseline.getTrafficSourcesJson())
                    .build());
        }

        domainSnapshotRepository.saveAllAndFlush(historicalSnapshots);
    }

    private ReportSummaryResponse buildSummary(Report report, String host, List<DomainSnapshot> latestTwo) {
        if (latestTwo.isEmpty()) {
            throw new ResourceNotFoundException("No snapshots found for domain: " + host);
        }

        DomainSnapshot latest = latestTwo.get(0);
        DomainSnapshot previous = latestTwo.size() > 1 ? latestTwo.get(1) : null;

        double domainTrustDelta = 0.0;
        long estOrganicTrafficDelta = 0L;
        double trafficChangePct = 0.0;
        int totalKeywordsDelta = 0;
        int seoScoreDelta = 0;

        if (previous != null) {
            domainTrustDelta = Math.round((latest.getDomainTrust() - previous.getDomainTrust()) * 10.0) / 10.0;
            estOrganicTrafficDelta = latest.getEstOrganicTraffic() - previous.getEstOrganicTraffic();
            if (previous.getEstOrganicTraffic() > 0) {
                trafficChangePct = Math.round(
                        ((double) estOrganicTrafficDelta / previous.getEstOrganicTraffic()) * 10_000.0
                ) / 100.0;
            }
            totalKeywordsDelta = latest.getTotalKeywords() - previous.getTotalKeywords();
            if (latest.getSeoScore() != null && previous.getSeoScore() != null) {
                seoScoreDelta = latest.getSeoScore() - previous.getSeoScore();
            }
        }

        return new ReportSummaryResponse(
                report.getId(),
                host,
                report.getLabel(),
                report.getCreatedAt(),
                latest.getDomainTrust(),
                latest.getGlobalRank(),
                latest.getEstOrganicTraffic(),
                latest.getTotalKeywords(),
                latest.getSeoScore(),
                latest.getPerformanceScore(),
                latest.getCapturedAt(),
                domainTrustDelta,
                estOrganicTrafficDelta,
                trafficChangePct,
                totalKeywordsDelta,
                seoScoreDelta
        );
    }

    private Report fetchOwnedReport(Long reportId, Long userId) {
        return reportRepository.findByIdAndUserId(reportId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found with id: " + reportId));
    }

    private String normalizeLabel(String label) {
        if (label == null) {
            return null;
        }
        String trimmed = label.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private double clampAndRound(double value, double min, double max) {
        double clamped = Math.max(min, Math.min(max, value));
        return Math.round(clamped * 10.0) / 10.0;
    }

    private int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private long seedFromHost(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(hash).getLong();
        } catch (NoSuchAlgorithmException ex) {
            return input.hashCode();
        }
    }
}
