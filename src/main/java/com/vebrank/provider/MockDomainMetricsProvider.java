package com.vebrank.provider;

import com.vebrank.provider.DomainMetricsResult.ChannelMetric;
import com.vebrank.provider.DomainMetricsResult.CountryMetric;
import com.vebrank.provider.DomainMetricsResult.KeywordMetric;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

@Component
public class MockDomainMetricsProvider implements DomainMetricsProvider {

    private static final List<String> CHANNEL_NAMES = List.of(
            "Organic Search",
            "Direct",
            "Referral",
            "Social",
            "Paid Search"
    );

    private static final List<String> COUNTRY_CODES = List.of(
            "US",
            "GB",
            "DE",
            "CA",
            "IN",
            "Other"
    );

    private static final List<KeywordTemplate> KEYWORD_TEMPLATES = List.of(
            new KeywordTemplate("{brand}", "/"),
            new KeywordTemplate("{brand} login", "/login"),
            new KeywordTemplate("{brand} pricing", "/pricing"),
            new KeywordTemplate("{brand} api", "/docs/api"),
            new KeywordTemplate("{brand} docs", "/docs"),
            new KeywordTemplate("{brand} dashboard", "/dashboard"),
            new KeywordTemplate("{brand} reviews", "/reviews"),
            new KeywordTemplate("{brand} alternatives", "/compare"),
            new KeywordTemplate("{brand} features", "/features"),
            new KeywordTemplate("{brand} integrations", "/integrations"),
            new KeywordTemplate("{brand} status", "/status"),
            new KeywordTemplate("{brand} support", "/support"),
            new KeywordTemplate("{brand} enterprise", "/enterprise"),
            new KeywordTemplate("{brand} free trial", "/signup"),
            new KeywordTemplate("{brand} sdk", "/docs/sdk"),
            new KeywordTemplate("{brand} webhooks", "/docs/webhooks"),
            new KeywordTemplate("{brand} security", "/security"),
            new KeywordTemplate("{brand} compliance", "/compliance"),
            new KeywordTemplate("{brand} billing", "/billing"),
            new KeywordTemplate("{brand} analytics", "/analytics"),
            new KeywordTemplate("{brand} blog", "/blog"),
            new KeywordTemplate("{brand} changelog", "/changelog"),
            new KeywordTemplate("{brand} careers", "/careers"),
            new KeywordTemplate("{brand} download", "/download"),
            new KeywordTemplate("{brand} app", "/app"),
            new KeywordTemplate("how to use {brand}", "/guides/getting-started"),
            new KeywordTemplate("best {brand} tools", "/solutions"),
            new KeywordTemplate("{brand} tutorial", "/guides/tutorial"),
            new KeywordTemplate("{brand} documentation", "/docs/overview"),
            new KeywordTemplate("{brand} starter guide", "/guides/quickstart"),
            new KeywordTemplate("{brand} vs competitors", "/compare/overview"),
            new KeywordTemplate("{brand} case studies", "/customers"),
            new KeywordTemplate("{brand} partner program", "/partners"),
            new KeywordTemplate("{brand} templates", "/templates"),
            new KeywordTemplate("{brand} automation", "/solutions/automation"),
            new KeywordTemplate("{brand} reporting", "/features/reporting"),
            new KeywordTemplate("{brand} team plan", "/pricing#teams"),
            new KeywordTemplate("{brand} mobile app", "/mobile"),
            new KeywordTemplate("{brand} chrome extension", "/extensions"),
            new KeywordTemplate("{brand} cli", "/docs/cli"),
            new KeywordTemplate("{brand} terraform provider", "/docs/terraform"),
            new KeywordTemplate("{brand} rest api", "/docs/rest"),
            new KeywordTemplate("{brand} graphql", "/docs/graphql"),
            new KeywordTemplate("{brand} sso setup", "/docs/sso"),
            new KeywordTemplate("{brand} audit logs", "/docs/audit-logs"),
            new KeywordTemplate("{brand} rate limits", "/docs/rate-limits"),
            new KeywordTemplate("{brand} migration guide", "/guides/migration"),
            new KeywordTemplate("{brand} faq", "/faq"),
            new KeywordTemplate("{brand} community", "/community"),
            new KeywordTemplate("{brand} contact", "/contact"),
            new KeywordTemplate("payment processing api", "/docs/api"),
            new KeywordTemplate("online checkout platform", "/solutions/checkout"),
            new KeywordTemplate("subscription billing software", "/pricing"),
            new KeywordTemplate("developer documentation", "/docs"),
            new KeywordTemplate("enterprise security compliance", "/security"),
            new KeywordTemplate("webhook integration guide", "/docs/webhooks"),
            new KeywordTemplate("rest api authentication", "/docs/auth"),
            new KeywordTemplate("analytics dashboard tools", "/analytics"),
            new KeywordTemplate("customer portal login", "/login"),
            new KeywordTemplate("cloud platform status", "/status"),
            new KeywordTemplate("automated workflow builder", "/solutions/automation"),
            new KeywordTemplate("saas billing integration", "/integrations")
    );

    @Override
    public DomainMetricsResult fetchMetrics(String normalizedHost) {
        Random random = new Random(seedFromHost(normalizedHost));

        double domainTrust = Math.round((2.0 + random.nextDouble() * 7.8) * 10.0) / 10.0;
        long globalRank = 500L + Math.round((10.0 - domainTrust) * 180_000L) + random.nextInt(50_000);
        int seoScore = 60 + random.nextInt(39);
        int performanceScore = 50 + random.nextInt(49);

        List<ChannelMetric> channels = generateChannelShares(random);
        List<CountryMetric> countries = generateCountryShares(random);
        List<KeywordMetric> keywords = generateKeywords(normalizedHost, domainTrust, random);

        long keywordTrafficSum = keywords.stream()
                .mapToLong(KeywordMetric::estTraffic)
                .sum();
        long multiplier = 4L + random.nextInt(8);
        long estOrganicTraffic = Math.max(keywordTrafficSum * multiplier, 1_000L);

        return new DomainMetricsResult(
                domainTrust,
                globalRank,
                estOrganicTraffic,
                seoScore,
                performanceScore,
                channels,
                countries,
                keywords
        );
    }

    private List<ChannelMetric> generateChannelShares(Random random) {
        int[] weights = {
                40 + random.nextInt(25),
                20 + random.nextInt(15),
                8 + random.nextInt(10),
                5 + random.nextInt(10),
                2 + random.nextInt(8)
        };
        double[] shares = normalizeToTenths(weights);
        List<ChannelMetric> result = new ArrayList<>(CHANNEL_NAMES.size());
        for (int i = 0; i < CHANNEL_NAMES.size(); i++) {
            result.add(new ChannelMetric(CHANNEL_NAMES.get(i), shares[i]));
        }
        return result;
    }

    private List<CountryMetric> generateCountryShares(Random random) {
        int[] weights = {
                35 + random.nextInt(25),
                10 + random.nextInt(12),
                8 + random.nextInt(10),
                6 + random.nextInt(8),
                5 + random.nextInt(10),
                8 + random.nextInt(12)
        };
        double[] shares = normalizeToTenths(weights);
        List<CountryMetric> result = new ArrayList<>(COUNTRY_CODES.size());
        for (int i = 0; i < COUNTRY_CODES.size(); i++) {
            result.add(new CountryMetric(COUNTRY_CODES.get(i), shares[i]));
        }
        return result;
    }

    private double[] normalizeToTenths(int[] weights) {
        int totalWeight = 0;
        for (int w : weights) {
            totalWeight += w;
        }

        int[] tenths = new int[weights.length];
        int remainingTenths = 1000;
        for (int i = 0; i < weights.length - 1; i++) {
            int share = (int) Math.round((weights[i] * 1000.0) / totalWeight);
            share = Math.min(share, remainingTenths);
            tenths[i] = share;
            remainingTenths -= share;
        }
        tenths[weights.length - 1] = remainingTenths;

        double[] percentages = new double[weights.length];
        for (int i = 0; i < tenths.length; i++) {
            percentages[i] = tenths[i] / 10.0;
        }
        return percentages;
    }

    private List<KeywordMetric> generateKeywords(String normalizedHost, double domainTrust, Random random) {
        String brand = extractBrand(normalizedHost);
        int count = 30 + random.nextInt(21); // 30..50 keywords

        List<KeywordTemplate> shuffled = new ArrayList<>(KEYWORD_TEMPLATES);
        Collections.shuffle(shuffled, random);

        List<KeywordMetric> keywords = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            KeywordTemplate template = shuffled.get(i);
            String keyword = template.pattern().replace("{brand}", brand);

            int position;
            if (i < 6) {
                position = 1 + random.nextInt(3);
            } else if (i < 16) {
                position = 4 + random.nextInt(7);
            } else if (i < 30) {
                position = 11 + random.nextInt(40);
            } else {
                position = 51 + random.nextInt(50);
            }

            long baseVolume = (long) (300 + random.nextInt(18_000) * (domainTrust / 5.0));
            if (i == 0) {
                baseVolume = Math.max(baseVolume, 25_000L);
            }

            double ctr = estimateCtr(position);
            long estTraffic = Math.max(1L, Math.round(baseVolume * ctr));
            String rankingUrl = "https://" + normalizedHost + template.path();

            keywords.add(new KeywordMetric(keyword, position, baseVolume, estTraffic, rankingUrl));
        }

        return keywords;
    }

    private String extractBrand(String normalizedHost) {
        int dotIndex = normalizedHost.indexOf('.');
        String rawBrand = dotIndex > 0 ? normalizedHost.substring(0, dotIndex) : normalizedHost;
        return rawBrand.replace('-', ' ');
    }

    private double estimateCtr(int position) {
        if (position == 1) return 0.30;
        if (position == 2) return 0.16;
        if (position == 3) return 0.10;
        if (position <= 5) return 0.06;
        if (position <= 10) return 0.03;
        if (position <= 20) return 0.012;
        return 0.004;
    }

    private long seedFromHost(String normalizedHost) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(normalizedHost.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(hash).getLong();
        } catch (NoSuchAlgorithmException ex) {
            return normalizedHost.hashCode();
        }
    }

    private record KeywordTemplate(String pattern, String path) {
    }
}
