package dev.assessment.waitlist.coursewaitlistservice.service;

import dev.assessment.waitlist.coursewaitlistservice.dto.EnrollmentResponse;
import dev.assessment.waitlist.coursewaitlistservice.model.EnrollmentResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static dev.assessment.waitlist.coursewaitlistservice.model.EnrollmentResult.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Plain JUnit tests for the service rules. No Spring context, no HTTP.
 * Each test builds its own service, so tests do not share state.
 */
class RegistrationServiceTest {

    // ---------- Criterion 1: capacity available ----------

    @Test
    void enrollsWhenSeatIsAvailable() {
        RegistrationService service = new RegistrationService(2);

        EnrollmentResponse response = service.validateAndSave("asha", true);

        assertEquals(ENROLLED, response.status());
        assertNull(response.position());
        assertStatus(service, "asha", ENROLLED, null);
        assertInvariants(service, 2, List.of("asha"));
    }

    // ---------- Criterion 2: full capacity and waitlist ----------

    @Test
    void waitlistsInArrivalOrderWhenCourseIsFull() {
        RegistrationService service = new RegistrationService(2);
        service.validateAndSave("asha", true);
        service.validateAndSave("ben", true);

        EnrollmentResponse first = service.validateAndSave("chitra", true);
        EnrollmentResponse second = service.validateAndSave("dev", true);

        assertEquals(WAITLISTED, first.status());
        assertEquals(1, first.position());
        assertEquals(WAITLISTED, second.status());
        assertEquals(2, second.position());
        assertInvariants(service, 2, List.of("asha", "ben", "chitra", "dev"));
    }

    @Test
    void duplicateEnrollWhileEnrolledChangesNothing() {
        RegistrationService service = new RegistrationService(1);
        service.validateAndSave("asha", true);
        service.validateAndSave("ben", true); // waitlisted #1

        EnrollmentResponse duplicate = service.validateAndSave("asha", true);

        assertEquals(ALREADY_ENROLLED, duplicate.status());
        assertStatus(service, "asha", ENROLLED, null);
        assertStatus(service, "ben", WAITLISTED, 1);
        assertInvariants(service, 1, List.of("asha", "ben"));
    }

    @Test
    void duplicateEnrollWhileWaitlistedKeepsOriginalPosition() {
        RegistrationService service = new RegistrationService(1);
        service.validateAndSave("asha", true);
        service.validateAndSave("ben", true);   // waitlisted #1
        service.validateAndSave("chitra", true); // waitlisted #2

        // Even a repeat request with a different flag must not change anything.
        EnrollmentResponse duplicate = service.validateAndSave("ben", false);

        assertEquals(ALREADY_WAITLISTED, duplicate.status());
        assertEquals(1, duplicate.position());
        assertStatus(service, "ben", WAITLISTED, 1);
        assertStatus(service, "chitra", WAITLISTED, 2);
        assertInvariants(service, 1, List.of("asha", "ben", "chitra"));
    }

    // ---------- Criterion 4: prerequisite failure ----------

    @Test
    void prerequisiteNotMetIsRejectedAndTakesNoSeat() {
        RegistrationService service = new RegistrationService(1);

        EnrollmentResponse rejected = service.validateAndSave("dev", false);

        assertEquals(PREREQ_NOT_MET, rejected.status());
        assertNull(rejected.position());
        assertStatus(service, "dev", NOT_ENROLLED, null);

        // The seat is still free for an eligible learner.
        assertEquals(ENROLLED, service.validateAndSave("asha", true).status());
        assertInvariants(service, 1, List.of("dev", "asha"));
    }

    @Test
    void prerequisiteNotMetIsNotWaitlistedAndNeverPromoted() {
        RegistrationService service = new RegistrationService(1);
        service.validateAndSave("asha", true);

        EnrollmentResponse rejected = service.validateAndSave("dev", false);
        assertEquals(PREREQ_NOT_MET, rejected.status());
        assertStatus(service, "dev", NOT_ENROLLED, null);

        EnrollmentResponse drop = service.deleteEnrollment("asha");
        assertEquals(DROPPED, drop.status());
        assertNull(drop.promotedLearnerId());
        assertStatus(service, "dev", NOT_ENROLLED, null);
        assertInvariants(service, 1, List.of("asha", "dev"));
    }

    @Test
    void missingPrerequisiteFlagIsTreatedAsNotMet() {
        RegistrationService service = new RegistrationService(1);

        EnrollmentResponse response = service.validateAndSave("dev", null);

        assertEquals(PREREQ_NOT_MET, response.status());
        assertStatus(service, "dev", NOT_ENROLLED, null);
    }

    // ---------- Criterion 3: drop and FIFO promotion ----------

    @Test
    void dropPromotesWaitlistedLearnersInArrivalOrder() {
        RegistrationService service = new RegistrationService(1);
        service.validateAndSave("asha", true);
        service.validateAndSave("ben", true);    // #1
        service.validateAndSave("chitra", true); // #2
        service.validateAndSave("dev", true);    // #3
        List<String> all = List.of("asha", "ben", "chitra", "dev");

        EnrollmentResponse firstDrop = service.deleteEnrollment("asha");
        assertEquals(DROPPED, firstDrop.status());
        assertEquals("ben", firstDrop.promotedLearnerId());
        assertStatus(service, "ben", ENROLLED, null);
        assertStatus(service, "chitra", WAITLISTED, 1);
        assertStatus(service, "dev", WAITLISTED, 2);
        assertInvariants(service, 1, all);

        EnrollmentResponse secondDrop = service.deleteEnrollment("ben");
        assertEquals("chitra", secondDrop.promotedLearnerId());
        assertStatus(service, "chitra", ENROLLED, null);
        assertStatus(service, "dev", WAITLISTED, 1);
        assertInvariants(service, 1, all);
    }

    @Test
    void dropWithEmptyWaitlistFreesTheSeat() {
        RegistrationService service = new RegistrationService(1);
        service.validateAndSave("asha", true);

        EnrollmentResponse drop = service.deleteEnrollment("asha");

        assertEquals(DROPPED, drop.status());
        assertNull(drop.promotedLearnerId());
        assertStatus(service, "asha", NOT_ENROLLED, null);
        assertEquals(ENROLLED, service.validateAndSave("ben", true).status());
        assertInvariants(service, 1, List.of("asha", "ben"));
    }

    @Test
    void droppingAWaitlistedLearnerPromotesNobodyAndShiftsTheQueue() {
        RegistrationService service = new RegistrationService(1);
        service.validateAndSave("asha", true);
        service.validateAndSave("ben", true);    // #1
        service.validateAndSave("chitra", true); // #2
        service.validateAndSave("dev", true);    // #3

        EnrollmentResponse drop = service.deleteEnrollment("ben");

        assertEquals(DROPPED, drop.status());
        assertNull(drop.promotedLearnerId());
        assertStatus(service, "asha", ENROLLED, null);
        assertStatus(service, "ben", NOT_ENROLLED, null);
        assertStatus(service, "chitra", WAITLISTED, 1);
        assertStatus(service, "dev", WAITLISTED, 2);
        assertInvariants(service, 1, List.of("asha", "ben", "chitra", "dev"));
    }

    // ---------- Criterion 5: invalid and repeated drops ----------

    @Test
    void dropOfUnknownLearnerReturnsNotEnrolledAndChangesNothing() {
        RegistrationService service = new RegistrationService(1);
        service.validateAndSave("asha", true);
        service.validateAndSave("ben", true);

        EnrollmentResponse drop = service.deleteEnrollment("ghost");

        assertEquals(NOT_ENROLLED, drop.status());
        assertNull(drop.promotedLearnerId());
        assertStatus(service, "asha", ENROLLED, null);
        assertStatus(service, "ben", WAITLISTED, 1);
        assertInvariants(service, 1, List.of("asha", "ben", "ghost"));
    }

    @Test
    void repeatedDropDoesNotPromoteAnyoneElse() {
        RegistrationService service = new RegistrationService(1);
        service.validateAndSave("asha", true);
        service.validateAndSave("ben", true);    // #1
        service.validateAndSave("chitra", true); // #2

        service.deleteEnrollment("asha"); // promotes ben
        EnrollmentResponse repeat = service.deleteEnrollment("asha");

        assertEquals(NOT_ENROLLED, repeat.status());
        assertNull(repeat.promotedLearnerId());
        assertStatus(service, "ben", ENROLLED, null);
        assertStatus(service, "chitra", WAITLISTED, 1); // still waiting, not promoted
        assertInvariants(service, 1, List.of("asha", "ben", "chitra"));
    }

    @Test
    void statusOfUnknownLearnerIsNotEnrolled() {
        RegistrationService service = new RegistrationService(1);

        assertStatus(service, "ghost", NOT_ENROLLED, null);
    }

    @Test
    void capacityMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> new RegistrationService(0));
        assertThrows(IllegalArgumentException.class, () -> new RegistrationService(-1));
    }

    // ---------- Criterion 6: concurrency ----------

    @Test
    void concurrentEnrollsNeverExceedCapacity() throws Exception {
        int capacity = 5;
        int learners = 50;
        RegistrationService service = new RegistrationService(capacity);

        List<String> ids = new ArrayList<>();
        List<Callable<EnrollmentResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < learners; i++) {
            String id = "L-" + i;
            ids.add(id);
            tasks.add(() -> service.validateAndSave(id, true));
        }

        List<EnrollmentResponse> results = runInParallel(tasks);

        long enrolled = results.stream().filter(r -> r.status() == ENROLLED).count();
        long waitlisted = results.stream().filter(r -> r.status() == WAITLISTED).count();
        assertEquals(capacity, enrolled);
        assertEquals(learners - capacity, waitlisted);

        // Every waitlisted learner got a distinct position from 1..45.
        Set<Integer> positions = results.stream()
                .filter(r -> r.status() == WAITLISTED)
                .map(EnrollmentResponse::position)
                .collect(Collectors.toSet());
        assertEquals(learners - capacity, positions.size());
        assertEquals(1, Collections.min(positions));
        assertEquals(learners - capacity, Collections.max(positions));

        assertInvariants(service, capacity, ids);
    }

    @Test
    void concurrentDuplicateRequestsCreateOnlyOneRecord() throws Exception {
        RegistrationService service = new RegistrationService(5);
        int attempts = 20;

        List<Callable<EnrollmentResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            tasks.add(() -> service.validateAndSave("asha", true));
        }

        List<EnrollmentResponse> results = runInParallel(tasks);

        assertEquals(1, results.stream().filter(r -> r.status() == ENROLLED).count());
        assertEquals(attempts - 1, results.stream().filter(r -> r.status() == ALREADY_ENROLLED).count());
        assertInvariants(service, 5, List.of("asha"));
    }

    // ---------- Helpers ----------

    private void assertStatus(RegistrationService service, String id,
                              EnrollmentResult expectedStatus, Integer expectedPosition) {
        EnrollmentResponse response = service.getEnrollmentStatus(id);
        assertEquals(expectedStatus, response.status(), "status of " + id);
        assertEquals(expectedPosition, response.position(), "position of " + id);
    }

    /**
     * Checks the invariants from DESIGN.md using only the public methods.
     * Pass every learner id the test has used.
     */
    private void assertInvariants(RegistrationService service, int capacity, Collection<String> ids) {
        long enrolled = 0;
        List<Integer> waitlistPositions = new ArrayList<>();

        for (String id : ids) {
            EnrollmentResponse response = service.getEnrollmentStatus(id);
            if (response.status() == ENROLLED) {
                enrolled++;
            } else if (response.status() == WAITLISTED) {
                waitlistPositions.add(response.position());
            }
        }

        // 1. Never more seats taken than capacity.
        assertTrue(enrolled <= capacity, "enrolled " + enrolled + " exceeds capacity " + capacity);

        // 2. Waitlist positions are exactly 1..n with no gaps or repeats.
        Collections.sort(waitlistPositions);
        for (int i = 0; i < waitlistPositions.size(); i++) {
            assertEquals(i + 1, waitlistPositions.get(i), "waitlist positions must be 1..n");
        }

        // 3. Someone is waiting only if the course is full.
        if (!waitlistPositions.isEmpty()) {
            assertEquals(capacity, enrolled, "learners are waiting while a seat is free");
        }
    }

    /** Runs all tasks at the same moment on separate threads and returns their results. */
    private List<EnrollmentResponse> runInParallel(List<Callable<EnrollmentResponse>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<EnrollmentResponse>> futures = new ArrayList<>();
            for (Callable<EnrollmentResponse> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();

            List<EnrollmentResponse> results = new ArrayList<>();
            for (Future<EnrollmentResponse> future : futures) {
                results.add(future.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
