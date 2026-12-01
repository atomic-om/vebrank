package com.vebrank.provider.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class OpenPageRankClientTest {

    private MockRestServiceServer server;
    private OpenPageRankClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openpagerank.com/api/v1.0");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OpenPageRankClient(builder.build(), "test-opr-key");
    }

    @Test
    void fetch_validResponse_extractsDomainTrustAndGlobalRank() {
        server.expect(requestTo("https://openpagerank.com/api/v1.0/getPageRank?domains%5B%5D=stripe.com"))
                .andExpect(header("API-OPR", "test-opr-key"))
                .andRespond(withSuccess("""
                        {
                          "status_code": 200,
                          "response": [
                            {
                              "status_code": 200,
                              "error": "",
                              "page_rank_integer": 8,
                              "page_rank_decimal": 7.64,
                              "rank": "153",
                              "domain": "stripe.com"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        Optional<OpenPageRankResult> result = client.fetch("stripe.com");

        assertTrue(result.isPresent());
        assertEquals(7.64, result.get().domainTrust());
        assertEquals(153L, result.get().globalRank());
        server.verify();
    }

    @Test
    void fetch_blankApiKey_returnsEmptyWithoutHttpCall() {
        OpenPageRankClient noKeyClient = new OpenPageRankClient(
                RestClient.builder().baseUrl("https://openpagerank.com/api/v1.0").build(),
                "   "
        );

        Optional<OpenPageRankResult> result = noKeyClient.fetch("stripe.com");

        assertTrue(result.isEmpty());
    }

    @Test
    void fetch_unrankedDomain_returnsEmpty() {
        server.expect(requestTo(containsString("/api/v1.0/getPageRank")))
                .andRespond(withSuccess("""
                        {
                          "status_code": 200,
                          "response": [
                            {
                              "status_code": 404,
                              "error": "Domain not found",
                              "page_rank_decimal": 0,
                              "rank": null,
                              "domain": "unknown-domain.example"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        Optional<OpenPageRankResult> result = client.fetch("unknown-domain.example");

        assertTrue(result.isEmpty());
        server.verify();
    }

    @Test
    void fetch_serverError_returnsEmptyWithoutThrowing() {
        server.expect(requestTo(containsString("/api/v1.0/getPageRank")))
                .andRespond(withServerError());

        Optional<OpenPageRankResult> result = assertDoesNotThrow(() -> client.fetch("stripe.com"));

        assertTrue(result.isEmpty());
        server.verify();
    }

    @Test
    void fetch_emptyResponseArrayAndClientError_returnsEmpty() {
        server.expect(requestTo(containsString("/api/v1.0/getPageRank")))
                .andRespond(withSuccess("""
                        {
                          "status_code": 200,
                          "response": []
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo(containsString("/api/v1.0/getPageRank")))
                .andRespond(withBadRequest());

        assertTrue(assertDoesNotThrow(() -> client.fetch("stripe.com")).isEmpty());
        assertTrue(assertDoesNotThrow(() -> client.fetch("stripe.com")).isEmpty());
        server.verify();
    }
}
