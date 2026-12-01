package com.vebrank.provider;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for domain metrics providers and external API clients.
 */
@Validated
@ConfigurationProperties(prefix = "vebrank.provider")
public record ProviderProperties(
        @DefaultValue("mock")
        ProviderMode mode,

        @Valid
        OpenPageRankProperties openPagerank,

        @Valid
        PageSpeedProperties pagespeed,

        @DefaultValue("4000")
        @Positive(message = "vebrank.provider.timeout-ms must be greater than 0")
        long timeoutMs
) {

    public static final String DEFAULT_OPEN_PAGERANK_BASE_URL = "https://openpagerank.com/api/v1.0";
    public static final String DEFAULT_PAGESPEED_BASE_URL = "https://www.googleapis.com/pagespeedonline/v5";

    public ProviderProperties {
        mode = mode != null ? mode : ProviderMode.MOCK;
        openPagerank = openPagerank != null
                ? openPagerank
                : new OpenPageRankProperties("", DEFAULT_OPEN_PAGERANK_BASE_URL);
        pagespeed = pagespeed != null
                ? pagespeed
                : new PageSpeedProperties("", DEFAULT_PAGESPEED_BASE_URL);
    }

    public enum ProviderMode {
        MOCK,
        HYBRID
    }

    public record OpenPageRankProperties(
            @DefaultValue("")
            String apiKey,

            @DefaultValue(DEFAULT_OPEN_PAGERANK_BASE_URL)
            String baseUrl
    ) {
        public OpenPageRankProperties {
            apiKey = apiKey != null ? apiKey : "";
            baseUrl = (baseUrl != null && !baseUrl.isBlank()) ? baseUrl : DEFAULT_OPEN_PAGERANK_BASE_URL;
        }
    }

    public record PageSpeedProperties(
            @DefaultValue("")
            String apiKey,

            @DefaultValue(DEFAULT_PAGESPEED_BASE_URL)
            String baseUrl
    ) {
        public PageSpeedProperties {
            apiKey = apiKey != null ? apiKey : "";
            baseUrl = (baseUrl != null && !baseUrl.isBlank()) ? baseUrl : DEFAULT_PAGESPEED_BASE_URL;
        }
    }
}
