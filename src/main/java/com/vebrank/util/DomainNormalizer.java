package com.vebrank.util;

import com.vebrank.exception.InvalidDomainException;

import java.util.Locale;
import java.util.regex.Pattern;

public final class DomainNormalizer {

    private static final int MAX_DOMAIN_LENGTH = 253;
    private static final Pattern IPV4_PATTERN = Pattern.compile("^\\d{1,3}(?:\\.\\d{1,3}){3}$");
    private static final Pattern LABEL_PATTERN = Pattern.compile("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$");
    private static final Pattern TLD_PATTERN = Pattern.compile("^(?:[a-z]{2,63}|xn--[a-z0-9]{2,59})$");

    private DomainNormalizer() {
    }

    public static String normalize(String rawDomain) {
        if (rawDomain == null || rawDomain.isBlank()) {
            throw new InvalidDomainException("Domain must not be blank");
        }

        String candidate = rawDomain.trim();
        if (candidate.chars().anyMatch(Character::isWhitespace)) {
            throw new InvalidDomainException("Domain must not contain spaces");
        }

        candidate = candidate.toLowerCase(Locale.ROOT);

        if (candidate.startsWith("http://")) {
            candidate = candidate.substring("http://".length());
        } else if (candidate.startsWith("https://")) {
            candidate = candidate.substring("https://".length());
        } else if (candidate.contains("://")) {
            throw new InvalidDomainException("Unsupported URL scheme in domain");
        }

        int stopIndex = firstStopIndex(candidate);
        if (stopIndex >= 0) {
            candidate = candidate.substring(0, stopIndex);
        }

        if (candidate.contains("@")) {
            throw new InvalidDomainException("Invalid domain format");
        }

        candidate = stripPort(candidate);

        while (candidate.endsWith(".")) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }

        if (candidate.startsWith("www.")) {
            candidate = candidate.substring("www.".length());
        }

        validateHost(candidate);
        return candidate;
    }

    private static int firstStopIndex(String value) {
        int slash = value.indexOf('/');
        int query = value.indexOf('?');
        int fragment = value.indexOf('#');

        int min = -1;
        for (int idx : new int[]{slash, query, fragment}) {
            if (idx >= 0 && (min < 0 || idx < min)) {
                min = idx;
            }
        }
        return min;
    }

    private static String stripPort(String hostPort) {
        int colonIndex = hostPort.indexOf(':');
        if (colonIndex < 0) {
            return hostPort;
        }
        if (hostPort.indexOf(':', colonIndex + 1) >= 0) {
            throw new InvalidDomainException("IP addresses and multi-colon hosts are not supported");
        }
        String portPart = hostPort.substring(colonIndex + 1);
        if (portPart.isEmpty() || !portPart.chars().allMatch(Character::isDigit)) {
            throw new InvalidDomainException("Invalid port in domain");
        }
        try {
            int port = Integer.parseInt(portPart);
            if (port < 1 || port > 65535) {
                throw new InvalidDomainException("Port must be between 1 and 65535");
            }
        } catch (NumberFormatException ex) {
            throw new InvalidDomainException("Port must be between 1 and 65535");
        }
        return hostPort.substring(0, colonIndex);
    }

    private static void validateHost(String host) {
        if (host.isEmpty() || host.length() > MAX_DOMAIN_LENGTH) {
            throw new InvalidDomainException("Invalid domain length");
        }
        if ("localhost".equals(host) || host.endsWith(".localhost")) {
            throw new InvalidDomainException("Localhost is not a valid public domain");
        }
        if (IPV4_PATTERN.matcher(host).matches()) {
            throw new InvalidDomainException("IP addresses are not supported");
        }

        String[] labels = host.split("\\.", -1);
        if (labels.length < 2) {
            throw new InvalidDomainException("Domain must include a valid top-level domain");
        }

        for (String label : labels) {
            if (!LABEL_PATTERN.matcher(label).matches()) {
                throw new InvalidDomainException("Invalid domain label: " + label);
            }
        }

        String tld = labels[labels.length - 1];
        if (!TLD_PATTERN.matcher(tld).matches()) {
            throw new InvalidDomainException("Domain must end with a valid top-level domain");
        }
    }
}
