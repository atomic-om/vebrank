package com.vebrank.controller;

import com.jayway.jsonpath.JsonPath;
import com.vebrank.repository.DomainRepository;
import com.vebrank.repository.DomainSnapshotRepository;
import com.vebrank.repository.KeywordRankingRepository;
import com.vebrank.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RankingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DomainRepository domainRepository;

    @Autowired
    private DomainSnapshotRepository domainSnapshotRepository;

    @Autowired
    private KeywordRankingRepository keywordRankingRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private String authToken;

    @BeforeEach
    void setUp() throws Exception {
        keywordRankingRepository.deleteAll();
        domainSnapshotRepository.deleteAll();
        domainRepository.deleteAll();
        userRepository.deleteAll();

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "analyst@vebrank.com",
                                  "password": "Password1!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        authToken = JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    @Test
    void rankingEndpoints_withoutJwt_returnUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/ranking/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/ranking/stripe.com/keywords"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/ranking/stripe.com/sources"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void analyze_normalizesDomainCaches24HoursAndRefreshesAfterExpiry() throws Exception {
        MvcResult firstResult = mockMvc.perform(post("/api/v1/ranking/analyze")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "https://www.Stripe.com/pricing/"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domain").value("stripe.com"))
                .andExpect(jsonPath("$.cached").value(false))
                .andExpect(jsonPath("$.domainTrust").isNumber())
                .andExpect(jsonPath("$.totalKeywords", allOf(greaterThanOrEqualTo(30), lessThanOrEqualTo(50))))
                .andExpect(jsonPath("$.capturedAt").isNotEmpty())
                .andReturn();

        int firstKeywords = JsonPath.read(firstResult.getResponse().getContentAsString(), "$.totalKeywords");

        // Second call within 24h hits cache
        mockMvc.perform(post("/api/v1/ranking/analyze")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domain").value("stripe.com"))
                .andExpect(jsonPath("$.cached").value(true))
                .andExpect(jsonPath("$.totalKeywords").value(firstKeywords));

        // Backdate snapshot > 24h -> cache miss and new snapshot created
        Timestamp expiredTimestamp = Timestamp.from(Instant.now().minus(25, ChronoUnit.HOURS));
        transactionTemplate.executeWithoutResult(status ->
                entityManager.createNativeQuery("UPDATE domain_snapshots SET captured_at = :ts")
                        .setParameter("ts", expiredTimestamp)
                        .executeUpdate()
        );

        mockMvc.perform(post("/api/v1/ranking/analyze")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(false));

        assertEquals(2L, domainSnapshotRepository.count());
    }

    @Test
    void analyze_invalidDomains_returnsBadRequest() throws Exception {
        for (String badDomain : List.of("localhost", "127.0.0.1", "notadomain", "bad domain.com")) {
            mockMvc.perform(post("/api/v1/ranking/analyze")
                            .header("Authorization", "Bearer " + authToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"domain": "%s"}
                                    """.formatted(badDomain)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        mockMvc.perform(post("/api/v1/ranking/analyze")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void keywordsAndSources_returnPaginatedKeywordsAndTrafficBreakdown() throws Exception {
        mockMvc.perform(post("/api/v1/ranking/analyze")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com"}
                                """))
                .andExpect(status().isOk());

        // Paginated keywords default sort=estTraffic,desc and VIA_DTO metadata
        MvcResult kwResult = mockMvc.perform(get("/api/v1/ranking/stripe.com/keywords?minPos=1&maxPos=10&page=0&size=5")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(lessThanOrEqualTo(5))))
                .andExpect(jsonPath("$.page.size").value(5))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.totalElements", greaterThan(0)))
                .andReturn();

        List<Integer> positions = JsonPath.read(kwResult.getResponse().getContentAsString(), "$.content[*].position");
        assertTrue(positions.stream().allMatch(pos -> pos >= 1 && pos <= 10));

        List<Number> traffic = JsonPath.read(kwResult.getResponse().getContentAsString(), "$.content[*].estTraffic");
        for (int i = 1; i < traffic.size(); i++) {
            assertTrue(traffic.get(i - 1).longValue() >= traffic.get(i).longValue());
        }

        // Invalid position range & sort property -> 400
        mockMvc.perform(get("/api/v1/ranking/stripe.com/keywords?minPos=20&maxPos=10")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/ranking/stripe.com/keywords?minPos=0")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/ranking/stripe.com/keywords?sort=unknownField")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/ranking/stripe.com/keywords?sort=snapshot.domain.normalizedHost")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        // Negative page / zero size clamped; oversized page size capped at max-page-size (100)
        mockMvc.perform(get("/api/v1/ranking/stripe.com/keywords?page=-1&size=0")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.size").value(20));

        mockMvc.perform(get("/api/v1/ranking/stripe.com/keywords?size=500")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(100));

        // Multi-dot domains in path variables are not truncated
        mockMvc.perform(post("/api/v1/ranking/analyze")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.co.uk"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domain").value("stripe.co.uk"));

        mockMvc.perform(get("/api/v1/ranking/stripe.co.uk/keywords")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements", greaterThan(0)));

        mockMvc.perform(get("/api/v1/ranking/stripe.co.uk/sources")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domain").value("stripe.co.uk"));

        // Traffic sources
        MvcResult sourcesResult = mockMvc.perform(get("/api/v1/ranking/stripe.com/sources")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domain").value("stripe.com"))
                .andExpect(jsonPath("$.capturedAt").isNotEmpty())
                .andExpect(jsonPath("$.channels", hasSize(5)))
                .andExpect(jsonPath("$.countries", hasSize(6)))
                .andReturn();

        List<Number> channelShares = JsonPath.read(sourcesResult.getResponse().getContentAsString(), "$.channels[*].percentage");
        double channelSum = channelShares.stream().mapToDouble(Number::doubleValue).sum();
        assertEquals(100.0, channelSum, 0.01);
    }

    @Test
    void keywordsAndSources_unknownDomain_returnNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/ranking/never-analyzed.com/keywords")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(get("/api/v1/ranking/never-analyzed.com/sources")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
