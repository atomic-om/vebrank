package com.vebrank.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class WebUiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void staticWebUiAssets_areAccessibleWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));

        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Get started with Vebrank")))
                .andExpect(content().string(containsString("data:image/svg+xml")));

        mockMvc.perform(get("/css/styles.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("--bg-page: #f8fafc")));

        mockMvc.perform(get("/js/api.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/v1/auth/login")));

        mockMvc.perform(get("/js/charts.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("refreshChartsTheme")));

        mockMvc.perform(get("/js/app.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("exportKeywordsCsv")));
    }

    @Test
    void protectedApiEndpoints_stillRequireJwtAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/reports"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/ranking/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com"}
                                """))
                .andExpect(status().isUnauthorized());
    }
}
