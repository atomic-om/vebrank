package com.vebrank.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OpenApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void apiDocs_isPublicAndIncludesExpectedMetadataSecurityAndPaths() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Vebrank API"))
                .andExpect(jsonPath("$.info.version").value("v1"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security", empty()))
                .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post.security", empty()))
                .andExpect(jsonPath("$.paths['/api/v1/ranking/analyze'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/reports'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/reports'].get.parameters").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/reports'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/reports'].post.parameters").doesNotExist());
    }

    @Test
    void swaggerUi_isPublicWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }

    @Test
    void protectedEndpoints_stillReturnUnauthorizedWithoutToken() throws Exception {
        mockMvc.perform(post("/api/v1/ranking/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/reports"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"domain": "stripe.com"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/v3/api-docs"))
                .andExpect(status().isUnauthorized());
    }
}
