package com.vebrank.controller;

import com.vebrank.dto.ranking.AnalyzeRequest;
import com.vebrank.dto.ranking.DomainOverviewResponse;
import com.vebrank.dto.ranking.KeywordRankingResponse;
import com.vebrank.dto.ranking.TrafficSourcesResponse;
import com.vebrank.service.RankingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ranking")
@RequiredArgsConstructor
public class RankingController {

    private final RankingService rankingService;

    @PostMapping("/analyze")
    public ResponseEntity<DomainOverviewResponse> analyze(@Valid @RequestBody AnalyzeRequest request) {
        return ResponseEntity.ok(rankingService.analyze(request.domain()));
    }

    @GetMapping("/{domain}/keywords")
    public ResponseEntity<Page<KeywordRankingResponse>> getKeywords(
            @PathVariable String domain,
            @RequestParam(defaultValue = "1") int minPos,
            @RequestParam(defaultValue = "100") int maxPos,
            @PageableDefault(size = 20, sort = "estTraffic", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(rankingService.getKeywords(domain, minPos, maxPos, pageable));
    }

    @GetMapping("/{domain}/sources")
    public ResponseEntity<TrafficSourcesResponse> getSources(@PathVariable String domain) {
        return ResponseEntity.ok(rankingService.getSources(domain));
    }
}
