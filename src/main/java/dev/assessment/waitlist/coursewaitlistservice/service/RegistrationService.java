package dev.assessment.waitlist.coursewaitlistservice.service;

import dev.assessment.waitlist.coursewaitlistservice.dto.EnrollmentResponse;
import dev.assessment.waitlist.coursewaitlistservice.model.EnrollmentResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class RegistrationService {

    private final int capacity;
    private final Set<String> enrolled = new LinkedHashSet<>();
    private final Set<String> waitlist = new LinkedHashSet<>();

    public RegistrationService(@Value("${course.capacity}") int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Course capacity must be greater than zero");
        }
        this.capacity = capacity;
    }

    public synchronized EnrollmentResponse validateAndSave(String learnerId, Boolean prerequisitesCompleted) {
        if (enrolled.contains(learnerId)) {
            return new EnrollmentResponse(learnerId, EnrollmentResult.ALREADY_ENROLLED, null, null);
        }
        if (waitlist.contains(learnerId)) {
            return new EnrollmentResponse(learnerId, EnrollmentResult.ALREADY_WAITLISTED, waitlistPosition(learnerId), null);
        }
        if (!Boolean.TRUE.equals(prerequisitesCompleted)) {
            return new EnrollmentResponse(learnerId, EnrollmentResult.PREREQ_NOT_MET, null, null);
        }
        if (enrolled.size() < capacity) {
            enrolled.add(learnerId);
            return new EnrollmentResponse(learnerId, EnrollmentResult.ENROLLED, null, null);
        }

        waitlist.add(learnerId);
        return new EnrollmentResponse(learnerId, EnrollmentResult.WAITLISTED, waitlist.size(), null);
    }

    public synchronized EnrollmentResponse deleteEnrollment(String learnerId) {
        if (enrolled.remove(learnerId)) {
            String promotedLearnerId = null;
            Iterator<String> waitlistIterator = waitlist.iterator();
            if (waitlistIterator.hasNext()) {
                promotedLearnerId = waitlistIterator.next();
                waitlistIterator.remove();
                enrolled.add(promotedLearnerId);
            }
            return new EnrollmentResponse(learnerId, EnrollmentResult.DROPPED, null, promotedLearnerId);
        }

        if (waitlist.remove(learnerId)) {
            return new EnrollmentResponse(learnerId, EnrollmentResult.DROPPED, null, null);
        }

        return new EnrollmentResponse(learnerId, EnrollmentResult.NOT_ENROLLED, null, null);
    }

    public synchronized EnrollmentResponse getEnrollmentStatus(String learnerId) {
        if (enrolled.contains(learnerId)) {
            return new EnrollmentResponse(learnerId, EnrollmentResult.ENROLLED, null, null);
        }

        int position = 1;
        for (String waitlistedLearnerId : waitlist) {
            if (waitlistedLearnerId.equals(learnerId)) {
                return new EnrollmentResponse(learnerId, EnrollmentResult.WAITLISTED, position, null);
            }
            position++;
        }

        return new EnrollmentResponse(learnerId, EnrollmentResult.NOT_ENROLLED, null, null);
    }

    private int waitlistPosition(String learnerId) {
        int position = 1;
        for (String waitlistedLearnerId : waitlist) {
            if (waitlistedLearnerId.equals(learnerId)) {
                return position;
            }
            position++;
        }
        throw new IllegalStateException("Learner is not in the waitlist");
    }
}
