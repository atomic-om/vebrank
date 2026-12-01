package com.vebrank.provider.client;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;

/**
 * Shared factory and logging helpers for {@link RestClient}-based API clients.
 */
final class RestClientSupport {

    private RestClientSupport() {
    }

    static RestClient create(String baseUrl, long timeoutMs) {
        Duration timeout = Duration.ofMillis(Math.max(1L, timeoutMs));
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);

        return RestClient.builder()
                .baseUrl(stripTrailingSlashes(baseUrl))
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * Formats an exception without its message so request URIs and query-string API keys are never logged.
     */
    static String describeException(Exception ex) {
        if (ex instanceof RestClientResponseException responseEx) {
            return responseEx.getClass().getSimpleName() + " (status " + responseEx.getStatusCode().value() + ")";
        }
        return ex.getClass().getSimpleName();
    }

    private static String stripTrailingSlashes(String url) {
        String result = url == null ? "" : url.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
