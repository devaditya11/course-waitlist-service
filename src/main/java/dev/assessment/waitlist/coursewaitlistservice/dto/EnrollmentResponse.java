package dev.assessment.waitlist.coursewaitlistservice.dto;

import dev.assessment.waitlist.coursewaitlistservice.model.EnrollmentResult;

public record EnrollmentResponse(String learnerId, EnrollmentResult status, Integer position, String promotedLearnerId) {}
