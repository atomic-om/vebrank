package com.vebrank.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "domain_snapshots",
        indexes = @Index(name = "idx_snapshot_domain_captured", columnList = "domain_id, captured_at")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DomainSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "domain_id", nullable = false)
    private Domain domain;

    @Column(name = "captured_at", nullable = false, updatable = false)
    private Instant capturedAt;

    @Column(name = "domain_trust", nullable = false)
    private double domainTrust;

    @Column(name = "global_rank")
    private Long globalRank;

    @Column(name = "est_organic_traffic", nullable = false)
    private long estOrganicTraffic;

    @Column(name = "total_keywords", nullable = false)
    private int totalKeywords;

    @Column(name = "seo_score")
    private Integer seoScore;

    @Column(name = "performance_score")
    private Integer performanceScore;

    @Column(name = "traffic_sources_json", columnDefinition = "TEXT")
    private String trafficSourcesJson;

    @PrePersist
    protected void onCreate() {
        if (capturedAt == null) {
            capturedAt = Instant.now();
        }
    }
}
