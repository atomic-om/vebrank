package com.vebrank.repository;

import com.vebrank.entity.DomainSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DomainSnapshotRepository extends JpaRepository<DomainSnapshot, Long> {
    Optional<DomainSnapshot> findTopByDomainIdAndCapturedAtAfterOrderByCapturedAtDesc(Long domainId, Instant cutoff);

    Optional<DomainSnapshot> findTopByDomainIdOrderByCapturedAtDesc(Long domainId);

    List<DomainSnapshot> findTop2ByDomainIdOrderByCapturedAtDesc(Long domainId);

    long countByDomainId(Long domainId);

    @Query("SELECT s FROM DomainSnapshot s WHERE s.domain.id IN :domainIds ORDER BY s.capturedAt DESC")
    List<DomainSnapshot> findAllByDomainIdInOrderByCapturedAtDesc(@Param("domainIds") Collection<Long> domainIds);

    List<DomainSnapshot> findByDomainIdAndCapturedAtAfterOrderByCapturedAtAsc(Long domainId, Instant cutoff);
}
