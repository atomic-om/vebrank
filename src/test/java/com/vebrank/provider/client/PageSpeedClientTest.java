package com.vebrank.provider.client;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.Optional;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class PageSpeedClientTest {

    @Test
    void fetch_withoutApiKey_omitsKeyAndRoundsCategoryScores() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://www.googleapis.com/pagespeedonline/v5");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PageSpeedClient client = new PageSpeedClient(builder.build(), "");

        server.expect(requestTo(allOf(
                        containsString("/pagespeedonline/v5/runPagespeed"),
                        not(containsString("key="))
                )))
                .andExpect(queryParam("url", "https://stripe.com"))
                .andExpect(queryParam("category", "performance", "seo"))
                .andExpect(queryParam("strategy", "desktop"))
                .andRespond(withSuccess("""
                        {
                          "lighthouseResult": {
                            "categories": {
                              "performance": { "score": 0.876 },
                              "seo": { "score": 0.924 }
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        Optional<PageSpeedResult> result = client.fetch("stripe.com");

        assertTrue(result.isPresent());
        assertEquals(92, result.get().seoScore());
        assertEquals(88, result.get().performanceScore());
        server.verify();
    }

    @Test
    void fetch_withApiKey_appendsKeyQueryParam() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://www.googleapis.com/pagespeedonline/v5");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PageSpeedClient client = new PageSpeedClient(builder.build(), "psi-secret");

        server.expect(requestTo(containsString("/pagespeedonline/v5/runPagespeed")))
                .andExpect(queryParam("key", "psi-secret"))
                .andRespond(withSuccess("""
                        {
                          "lighthouseResult": {
                            "categories": {
                              "performance": { "score": 1.0 },
                              "seo": { "score": 0.95 }
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        Optional<PageSpeedResult> result = client.fetch("stripe.com");

        assertTrue(result.isPresent());
        assertEquals(95, result.get().seoScore());
        assertEquals(100, result.get().performanceScore());
        server.verify();
    }

    @Test
    void fetch_missingFieldsOrErrorOrTimeout_returnsEmptyWithoutThrowing() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://www.googleapis.com/pagespeedonline/v5");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PageSpeedClient client = new PageSpeedClient(builder.build(), "");

        server.expect(requestTo(containsString("/runPagespeed")))
                .andRespond(withSuccess("""
                        { "lighthouseResult": { "categories": {} } }
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo(containsString("/runPagespeed")))
                .andRespond(withBadRequest());

        server.expect(requestTo(containsString("/runPagespeed")))
                .andRespond(request -> {
                    throw new ResourceAccessException("Read timed out");
                });

        assertTrue(assertDoesNotThrow(() -> client.fetch("stripe.com")).isEmpty());
        assertTrue(assertDoesNotThrow(() -> client.fetch("stripe.com")).isEmpty());
        assertTrue(assertDoesNotThrow(() -> client.fetch("stripe.com")).isEmpty());
        server.verify();
    }

    @Test
    void fetch_serverErrorWithApiKey_returnsEmptyWithoutThrowing() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://www.googleapis.com/pagespeedonline/v5");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PageSpeedClient client = new PageSpeedClient(builder.build(), "psi-secret");

        server.expect(requestTo(containsString("/pagespeedonline/v5/runPagespeed")))
                .andExpect(queryParam("key", "psi-secret"))
                .andRespond(withServerError());

        Optional<PageSpeedResult> result = assertDoesNotThrow(() -> client.fetch("stripe.com"));

        assertTrue(result.isEmpty());
        server.verify();
    }
}
