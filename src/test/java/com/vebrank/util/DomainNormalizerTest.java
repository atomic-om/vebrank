package com.vebrank.util;

import com.vebrank.exception.InvalidDomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DomainNormalizerTest {

    @ParameterizedTest
    @CsvSource({
            "https://www.Stripe.com/pricing/, stripe.com",
            "http://WWW.Example.ORG:8080/path?a=1#top, example.org",
            "  https://sub.domain.co.uk/test  , sub.domain.co.uk",
            "github.com/, github.com",
            "www.openai.com, openai.com",
            "cloudflare.com., cloudflare.com"
    })
    void normalize_validInputs_returnsNormalizedHost(String input, String expected) {
        assertEquals(expected, DomainNormalizer.normalize(input));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "   ",
            "localhost",
            "http://localhost:8080/api",
            "app.localhost",
            "127.0.0.1",
            "https://192.168.1.1/login",
            "stripe .com",
            "stripe",
            "www.stripe",
            "ftp://stripe.com",
            "-bad.com",
            "bad-.com",
            "bad..com",
            "example.123",
            "user@stripe.com",
            "[::1]",
            "stripe.com:",
            "https://stripe.com:/pricing",
            "stripe.com:0",
            "stripe.com:65536",
            "stripe.com:999999999999",
            "stripe.com:abc"
    })
    void normalize_invalidInputs_throwsInvalidDomainException(String input) {
        assertThrows(InvalidDomainException.class, () -> DomainNormalizer.normalize(input));
    }

    @Test
    void normalize_preservesSubdomainsOtherThanWww() {
        assertEquals("docs.stripe.com", DomainNormalizer.normalize("https://docs.stripe.com/api"));
    }
}
