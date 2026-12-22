package dev.assessment.waitlist.coursewaitlistservice.service;

import dev.assessment.waitlist.coursewaitlistservice.dto.EnrollmentResponse;
import dev.assessment.waitlist.coursewaitlistservice.model.EnrollmentResult;

import java.util.*;

public class RegistrationService {

    Set<String> enrolled = new LinkedHashSet<>();
    Set<String> waitlist  = new LinkedHashSet<>();

    public EnrollmentResponse validateAndSave(String  learnerId, Boolean prerequisitesCompleted) {

        if (prerequisitesCompleted == false) {
            return new EnrollmentResponse( learnerId, EnrollmentResult.PREREQ_NOT_MET, null, null);
        }
        if (enrolled.contains( learnerId)) {
            return new EnrollmentResponse( learnerId, EnrollmentResult.ALREADY_ENROLLED, null, null);
        }
        if (waitlist.contains( learnerId)){
            return new EnrollmentResponse( learnerId, EnrollmentResult.ALREADY_WAITLISTED, null, null);
        }
        enrolled.add(learnerId);
        return new EnrollmentResponse(learnerId, EnrollmentResult.ENROLLED, null, null);
    }
}
