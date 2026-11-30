package com.vebrank.dto.report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateReportRequest(
        @NotBlank(message = "Domain is required")
        @Size(max = 512, message = "Domain must not exceed 512 characters")
        String domain,

        @Size(max = 100, message = "Label must not exceed 100 characters")
        String label
) {
}
