package dev.assessment.waitlist.coursewaitlistservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record EnrollRequest(@NotBlank String learnerId, @NotNull Boolean prerequisitesCompleted) {}
