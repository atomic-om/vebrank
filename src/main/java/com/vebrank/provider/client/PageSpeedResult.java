package com.vebrank.provider.client;

/**
 * Live Lighthouse SEO and performance scores (0-100) returned by Google PageSpeed Insights.
 */
public record PageSpeedResult(int seoScore, int performanceScore) {
}
