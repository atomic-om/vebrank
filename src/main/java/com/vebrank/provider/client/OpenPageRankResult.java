package com.vebrank.provider.client;

/**
 * Live authority and rank metrics returned by the Open PageRank API.
 */
public record OpenPageRankResult(double domainTrust, long globalRank) {
}
