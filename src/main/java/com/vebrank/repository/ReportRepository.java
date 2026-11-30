package com.vebrank.repository;

import com.vebrank.entity.Report;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReportRepository extends JpaRepository<Report, Long> {

    @Query("SELECT r FROM Report r JOIN FETCH r.domain WHERE r.user.id = :userId ORDER BY r.createdAt DESC")
    List<Report> findAllByUserIdOrderByCreatedAtDesc(@Param("userId") Long userId);

    @Query("SELECT r FROM Report r JOIN FETCH r.domain WHERE r.id = :id AND r.user.id = :userId")
    Optional<Report> findByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    boolean existsByUserIdAndDomainId(Long userId, Long domainId);
}
