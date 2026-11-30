package com.vebrank.dto.ranking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnalyzeRequest(
        @NotBlank(message = "Domain is required")
        @Size(max = 512, message = "Domain must not exceed 512 characters")
        String domain
) {
}
