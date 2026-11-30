package com.vebrank.dto.report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CompareDomainsRequest(
        @NotEmpty(message = "Domains list is required")
        @Size(min = 2, max = 3, message = "Compare requires between 2 and 3 domains")
        List<@NotBlank(message = "Domain must not be blank") @Size(max = 512, message = "Domain must not exceed 512 characters") String> domains
) {
}
