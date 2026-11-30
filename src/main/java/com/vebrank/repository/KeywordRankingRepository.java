package com.vebrank.repository;

import com.vebrank.entity.KeywordRanking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KeywordRankingRepository extends JpaRepository<KeywordRanking, Long> {
    Page<KeywordRanking> findBySnapshotIdAndPositionBetween(Long snapshotId, int minPos, int maxPos, Pageable pageable);
}
