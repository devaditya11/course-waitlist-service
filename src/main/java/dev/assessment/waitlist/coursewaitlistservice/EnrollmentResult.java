package dev.assessment.waitlist.coursewaitlistservice;

public enum EnrollmentResult {
    ENROLLED,
    WAITLISTED,
    ALREADY_ENROLLED,
    ALREADY_WAITLISTED,
    PREREQ_NOT_MET,
    UNKNOWN_LEARNER,
    DROPPED,
    NOT_ENROLLED
}
