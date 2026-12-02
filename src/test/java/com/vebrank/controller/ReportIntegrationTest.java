package com.vebrank.controller;

import com.jayway.jsonpath.JsonPath;
import com.vebrank.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ReportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private KeywordRankingRepository keywordRankingRepository;

    @Autowired
    private DomainSnapshotRepository domainSnapshotRepository;

    @Autowired
    private DomainRepository domainRepository;

    @Autowired
    private UserRepository userRepository;

    private String userAToken;
    private String userBToken;

    @BeforeEach
    void setUp() throws Exception {
        reportRepository.deleteAll();
        keywordRankingRepository.deleteAll();
        domainSnapshotRepository.deleteAll();
        domainRepository.deleteAll();
        userRepository.deleteAll();

        userAToken = registerUser("owner@vebrank.com", "Password1!");
        userBToken = registerUser("other@vebrank.com", "Password1!");
    }

    @Test
    void reportEndpoints_withoutJwt_returnUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/reports"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/reports/1/refresh"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/reports/1/history"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/reports/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domains": ["stripe.com", "paypal.com"]}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/v1/reports/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createReport_backfillsHistoryAndRejectsDuplicatesForSameUser() throws Exception {
        mockMvc.perform(post("/api/v1/reports")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "https://www.Stripe.com/pricing", "label": "  Primary Site  "}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.domain").value("stripe.com"))
                .andExpect(jsonPath("$.label").value("Primary Site"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.domainTrust").isNumber())
                .andExpect(jsonPath("$.estOrganicTraffic").isNumber())
                .andExpect(jsonPath("$.domainTrustDelta").isNumber())
                .andExpect(jsonPath("$.estOrganicTrafficDelta").isNumber())
                .andExpect(jsonPath("$.trafficChangePct").isNumber())
                .andExpect(jsonPath("$.totalKeywordsDelta").isNumber())
                .andExpect(jsonPath("$.seoScoreDelta").isNumber());

        // 1 current snapshot + 3 backfilled snapshots (-90d, -60d, -30d)
        assertEquals(4L, domainSnapshotRepository.count());

        // Duplicate domain for same user -> 409 Conflict
        mockMvc.perform(post("/api/v1/reports")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com", "label": "Duplicate"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Different user can track the same domain independently
        mockMvc.perform(post("/api/v1/reports")
                        .header("Authorization", "Bearer " + userBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com", "label": "Competitor"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.domain").value("stripe.com"));

        // Shared domain snapshots are NOT duplicated on second user's report
        assertEquals(4L, domainSnapshotRepository.count());
    }

    @Test
    void listReports_isScopedToCurrentUser() throws Exception {
        createReport(userAToken, "stripe.com", "Primary");
        createReport(userAToken, "linear.app", "Product");
        createReport(userBToken, "paypal.com", "User B Site");

        mockMvc.perform(get("/api/v1/reports")
                        .header("Authorization", "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].domain", containsInAnyOrder("stripe.com", "linear.app")));

        mockMvc.perform(get("/api/v1/reports")
                        .header("Authorization", "Bearer " + userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].domain").value("paypal.com"));
    }

    @Test
    void userIsolation_otherUserGetsNotFoundOnRefreshHistoryAndDelete() throws Exception {
        long reportId = createReport(userAToken, "stripe.com", "Primary");

        mockMvc.perform(post("/api/v1/reports/" + reportId + "/refresh")
                        .header("Authorization", "Bearer " + userBToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(get("/api/v1/reports/" + reportId + "/history")
                        .header("Authorization", "Bearer " + userBToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(delete("/api/v1/reports/" + reportId)
                        .header("Authorization", "Bearer " + userBToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void refreshReport_forcesNewSnapshotAndReturnsDeltas() throws Exception {
        long reportId = createReport(userAToken, "stripe.com", "Primary");
        assertEquals(4L, domainSnapshotRepository.count());

        mockMvc.perform(post("/api/v1/reports/" + reportId + "/refresh")
                        .header("Authorization", "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reportId))
                .andExpect(jsonPath("$.domain").value("stripe.com"))
                .andExpect(jsonPath("$.domainTrustDelta").isNumber())
                .andExpect(jsonPath("$.estOrganicTrafficDelta").isNumber())
                .andExpect(jsonPath("$.trafficChangePct").isNumber())
                .andExpect(jsonPath("$.totalKeywordsDelta").isNumber())
                .andExpect(jsonPath("$.seoScoreDelta").isNumber());

        assertEquals(5L, domainSnapshotRepository.count());
    }

    @Test
    void getHistory_returnsChronologicalPointsAndValidatesDaysRange() throws Exception {
        long reportId = createReport(userAToken, "stripe.com", "Primary");

        MvcResult result = mockMvc.perform(get("/api/v1/reports/" + reportId + "/history?days=90")
                        .header("Authorization", "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportId").value(reportId))
                .andExpect(jsonPath("$.domain").value("stripe.com"))
                .andExpect(jsonPath("$.label").value("Primary"))
                .andExpect(jsonPath("$.history", hasSize(4)))
                .andReturn();

        List<String> timestamps = JsonPath.read(result.getResponse().getContentAsString(), "$.history[*].capturedAt");
        for (int i = 1; i < timestamps.size(); i++) {
            Instant prev = Instant.parse(timestamps.get(i - 1));
            Instant curr = Instant.parse(timestamps.get(i));
            assertFalse(curr.isBefore(prev), "History points should be in chronological order");
        }

        // days=30 should include -30d and now (2 points)
        mockMvc.perform(get("/api/v1/reports/" + reportId + "/history?days=30")
                        .header("Authorization", "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history", hasSize(2)));

        // days=2 or days=400 -> 400 Bad Request
        mockMvc.perform(get("/api/v1/reports/" + reportId + "/history?days=2")
                        .header("Authorization", "Bearer " + userAToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/v1/reports/" + reportId + "/history?days=400")
                        .header("Authorization", "Bearer " + userAToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void compareDomains_returnsSideBySideMetricsSharedAndGapsAndValidatesInput() throws Exception {
        mockMvc.perform(post("/api/v1/reports/compare")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domains": ["stripe.com", "paypal.com", "adyen.com"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domains", hasSize(3)))
                .andExpect(jsonPath("$.domains[0].domain").value("stripe.com"))
                .andExpect(jsonPath("$.domains[1].domain").value("paypal.com"))
                .andExpect(jsonPath("$.domains[2].domain").value("adyen.com"))
                .andExpect(jsonPath("$.sharedKeywords").isArray())
                .andExpect(jsonPath("$.keywordGaps").isArray())
                .andExpect(jsonPath("$.keywordGaps", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$.keywordGaps", hasSize(lessThanOrEqualTo(20))))
                .andExpect(jsonPath("$.keywordGaps[0].competitorPosition", lessThanOrEqualTo(20)));

        // 1 domain -> 400
        mockMvc.perform(post("/api/v1/reports/compare")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domains": ["stripe.com"]}
                                """))
                .andExpect(status().isBadRequest());

        // Duplicate normalized domains -> 400
        mockMvc.perform(post("/api/v1/reports/compare")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domains": ["stripe.com", "https://www.Stripe.com/pricing"]}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteReport_removesReportWithoutDeletingSharedDomainData() throws Exception {
        long reportId = createReport(userAToken, "stripe.com", "Primary");

        mockMvc.perform(delete("/api/v1/reports/" + reportId)
                        .header("Authorization", "Bearer " + userAToken))
                .andExpect(status().isNoContent());

        assertEquals(0L, reportRepository.count());
        assertEquals(1L, domainRepository.count());
        assertEquals(4L, domainSnapshotRepository.count());
        assertTrue(keywordRankingRepository.count() > 0);
    }

    private long createReport(String token, String domain, String label) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/reports")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "%s", "label": "%s"}
                                """.formatted(domain, label)))
                .andExpect(status().isCreated())
                .andReturn();

        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private String registerUser(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}
                                """.formatted(email, password)))
                .andExpect(status().isCreated())
                .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }
}
