package dev.assessment.waitlist.coursewaitlistservice.dto;

import jakarta.validation.constraints.NotBlank;

public record EnrollRequest(@NotBlank String learnerId, @NotBlank Boolean prerequisitesCompleted) {}
