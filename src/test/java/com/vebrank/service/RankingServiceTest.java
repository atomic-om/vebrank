package com.vebrank.service;

import com.vebrank.dto.ranking.DomainOverviewResponse;
import com.vebrank.entity.Domain;
import com.vebrank.entity.DomainSnapshot;
import com.vebrank.provider.DomainMetricsProvider;
import com.vebrank.provider.DomainMetricsResult;
import com.vebrank.repository.DomainRepository;
import com.vebrank.repository.DomainSnapshotRepository;
import com.vebrank.repository.KeywordRankingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RankingServiceTest {

    @Mock
    private DomainRepository domainRepository;

    @Mock
    private DomainSnapshotRepository domainSnapshotRepository;

    @Mock
    private KeywordRankingRepository keywordRankingRepository;

    @Mock
    private DomainMetricsProvider domainMetricsProvider;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Test
    void analyze_nullMetricsLists_persistsCleanlyWithoutNullPointerException() {
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));

        Domain domain = Domain.builder().id(1L).normalizedHost("example.com").build();
        when(domainRepository.findByNormalizedHost("example.com")).thenReturn(Optional.of(domain));
        when(domainRepository.getReferenceById(1L)).thenReturn(domain);
        when(domainSnapshotRepository.findTopByDomainIdAndCapturedAtAfterOrderByCapturedAtDesc(eq(1L), any()))
                .thenReturn(Optional.empty());

        when(domainMetricsProvider.fetchMetrics("example.com"))
                .thenReturn(new DomainMetricsResult(5.5, 1000L, 5000L, 80, 90, null, null, null));

        when(domainSnapshotRepository.saveAndFlush(any(DomainSnapshot.class))).thenAnswer(inv -> {
            DomainSnapshot snapshot = inv.getArgument(0);
            snapshot.setCapturedAt(Instant.now());
            return snapshot;
        });

        RankingService service = new RankingService(
                domainRepository,
                domainSnapshotRepository,
                keywordRankingRepository,
                domainMetricsProvider,
                new ObjectMapper(),
                transactionManager
        );

        DomainOverviewResponse response = assertDoesNotThrow(() -> service.analyze("example.com"));

        assertEquals("example.com", response.domain());
        assertEquals(0, response.totalKeywords());
        verify(keywordRankingRepository).saveAll(List.of());
    }
}
