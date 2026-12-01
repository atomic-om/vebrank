package com.vebrank.provider.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.vebrank.provider.ProviderProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Client for fetching domain trust and global rank from the Open PageRank API.
 */
@Component
public class OpenPageRankClient {

    private static final Logger log = LoggerFactory.getLogger(OpenPageRankClient.class);
    private static final String API_KEY_HEADER = "API-OPR";

    private final RestClient restClient;
    private final String apiKey;

    @Autowired
    public OpenPageRankClient(ProviderProperties properties) {
        this(
                RestClientSupport.create(properties.openPagerank().baseUrl(), properties.timeoutMs()),
                properties.openPagerank().apiKey()
        );
    }

    OpenPageRankClient(RestClient restClient, String apiKey) {
        this.restClient = restClient;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    /**
     * Queries Open PageRank for the given normalized host and returns {@link Optional#empty()}
     * when the API key is missing, the request fails, or the domain is unranked.
     */
    public Optional<OpenPageRankResult> fetch(String normalizedHost) {
        if (apiKey.isBlank() || normalizedHost == null || normalizedHost.isBlank()) {
            return Optional.empty();
        }

        try {
            OpenPageRankApiResponse body = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/getPageRank")
                            .queryParam("domains[]", "{host}")
                            .build(normalizedHost))
                    .header(API_KEY_HEADER, apiKey)
                    .retrieve()
                    .body(OpenPageRankApiResponse.class);

            return extractResult(body, normalizedHost);
        } catch (Exception ex) {
            log.debug("OpenPageRank lookup failed for {}: {}", normalizedHost, RestClientSupport.describeException(ex));
            return Optional.empty();
        }
    }

    private Optional<OpenPageRankResult> extractResult(OpenPageRankApiResponse body, String normalizedHost) {
        if (body == null || body.response() == null || body.response().isEmpty()) {
            return Optional.empty();
        }
        if (body.status_code() != null && body.status_code() != 200) {
            return Optional.empty();
        }

        OpenPageRankEntry entry = body.response().stream()
                .filter(Objects::nonNull)
                .filter(item -> item.domain() == null || item.domain().equalsIgnoreCase(normalizedHost))
                .findFirst()
                .orElse(null);

        if (entry == null) {
            return Optional.empty();
        }
        if (entry.status_code() != null && entry.status_code() != 200) {
            return Optional.empty();
        }
        if (entry.error() != null && !entry.error().isBlank()) {
            return Optional.empty();
        }

        Double rawPageRank = entry.page_rank_decimal();
        if (rawPageRank == null || !Double.isFinite(rawPageRank)) {
            return Optional.empty();
        }

        Long globalRank = parseRank(entry.rank());
        if (globalRank == null || globalRank <= 0L) {
            return Optional.empty();
        }

        double domainTrust = Math.max(0.0, Math.min(10.0, rawPageRank));
        return Optional.of(new OpenPageRankResult(domainTrust, globalRank));
    }

    private Long parseRank(String rawRank) {
        if (rawRank == null || rawRank.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(rawRank.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OpenPageRankApiResponse(
            Integer status_code,
            List<OpenPageRankEntry> response
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OpenPageRankEntry(
            Integer status_code,
            String error,
            Double page_rank_decimal,
            String rank,
            String domain
    ) {
    }
}
