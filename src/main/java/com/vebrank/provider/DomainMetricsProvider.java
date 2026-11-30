package com.vebrank.provider;

public interface DomainMetricsProvider {
    DomainMetricsResult fetchMetrics(String normalizedHost);
}
