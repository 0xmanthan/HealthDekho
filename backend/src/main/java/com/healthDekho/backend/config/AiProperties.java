package com.healthDekho.backend.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** FR-2 settings. */
@Validated
@ConfigurationProperties(prefix = "healthdekho.ai")
public record AiProperties(
        @Min(1) @Max(10) int maxRecommendations) {
}
