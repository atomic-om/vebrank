package com.vebrank.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
        name = "keyword_rankings",
        indexes = @Index(name = "idx_keyword_snapshot_position", columnList = "snapshot_id, position")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class KeywordRanking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snapshot_id", nullable = false)
    private DomainSnapshot snapshot;

    @Column(nullable = false)
    private String keyword;

    @Column(nullable = false)
    private int position;

    @Column(name = "search_volume", nullable = false)
    private long searchVolume;

    @Column(name = "est_traffic", nullable = false)
    private long estTraffic;

    @Column(name = "ranking_url", nullable = false, length = 512)
    private String rankingUrl;
}
