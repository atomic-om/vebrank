package com.vebrank.dto.ranking;

import java.time.Instant;
import java.util.List;

public record TrafficSourcesResponse(
        String domain,
        Instant capturedAt,
        List<ChannelShare> channels,
        List<CountryShare> countries
) {
    public record ChannelShare(String channel, double percentage) {
    }

    public record CountryShare(String country, double percentage) {
    }
}
