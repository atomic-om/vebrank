package com.vebrank.provider.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.vebrank.provider.ProviderProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;

/**
 * Client for fetching desktop SEO and performance scores from Google PageSpeed Insights v5.
 */
@Component
public class PageSpeedClient {

    private static final Logger log = LoggerFactory.getLogger(PageSpeedClient.class);

    private final RestClient restClient;
    private final String apiKey;

    @Autowired
    public PageSpeedClient(ProviderProperties properties) {
        this(
                RestClientSupport.create(properties.pagespeed().baseUrl(), properties.timeoutMs()),
                properties.pagespeed().apiKey()
        );
    }

    PageSpeedClient(RestClient restClient, String apiKey) {
        this.restClient = restClient;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    /**
     * Queries Google PageSpeed Insights for {@code https://{normalizedHost}} and returns
     * {@link Optional#empty()} on timeout, HTTP error, or missing category scores.
     */
    public Optional<PageSpeedResult> fetch(String normalizedHost) {
        if (normalizedHost == null || normalizedHost.isBlank()) {
            return Optional.empty();
        }

        try {
            PageSpeedApiResponse body = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder
                                .path("/runPagespeed")
                                .queryParam("url", "https://{host}")
                                .queryParam("category", "performance")
                                .queryParam("category", "seo")
                                .queryParam("strategy", "desktop");
                        if (!apiKey.isBlank()) {
                            uriBuilder.queryParam("key", "{key}");
                            return uriBuilder.build(normalizedHost, apiKey);
                        }
                        return uriBuilder.build(normalizedHost);
                    })
                    .retrieve()
                    .body(PageSpeedApiResponse.class);

            return extractResult(body);
        } catch (Exception ex) {
            log.debug("PageSpeed lookup failed for {}: {}", normalizedHost, RestClientSupport.describeException(ex));
            return Optional.empty();
        }
    }

    private Optional<PageSpeedResult> extractResult(PageSpeedApiResponse body) {
        if (body == null || body.lighthouseResult() == null || body.lighthouseResult().categories() == null) {
            return Optional.empty();
        }

        Categories categories = body.lighthouseResult().categories();
        CategoryScore seo = categories.seo();
        CategoryScore performance = categories.performance();
        if (seo == null || seo.score() == null || performance == null || performance.score() == null) {
            return Optional.empty();
        }
        if (!Double.isFinite(seo.score()) || !Double.isFinite(performance.score())) {
            return Optional.empty();
        }

        return Optional.of(new PageSpeedResult(
                toPercentScore(seo.score()),
                toPercentScore(performance.score())
        ));
    }

    private int toPercentScore(double rawScore) {
        int rounded = (int) Math.round(rawScore * 100.0);
        return Math.max(0, Math.min(100, rounded));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PageSpeedApiResponse(LighthouseResult lighthouseResult) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record LighthouseResult(Categories categories) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Categories(CategoryScore seo, CategoryScore performance) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CategoryScore(Double score) {
    }
}
