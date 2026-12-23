# AI Prompt and Use Record

**Tool:** Claude (chat interface), Devin
**Period:** 21 to 23 December 2026
**Data shared with the AI:** the assessment brief, my design ideas and my source files. No credentials, real learner data or employer-specific details.


## 1. How I used AI

I worked in stages:

1. **Walked through the brief.** Went over the scope boundaries and example scenarios with AI, and drafted questions for the hiring contact.
2. **Brainstormed the design.** Proposed my own first design, then used AI as a sounding board to find weaknesses and work through edge cases. I made the decisions, including rejecting one design AI proposed.
3. **Implemented the code.** I wrote the controller, service, DTOs and configuration, and went back to AI with specific questions while doing so. A few shapes in my code came from AI suggestions, listed below.
4. **Had AI review the implementation.** I shared my source files and decided which findings to act on.
5. **Asked AI to draft documents and tests.** `Design.md` (first the assumptions, later a fuller version aligned to the finished code), an initial test suite, and this record. I reviewed each against the code.

| Activity | AI role | My role |
|---|---|---|
| Understanding the brief | Walked through scope and examples, listed questions for the hiring contact | Read the acceptance criteria, set the scope |
| Design and edge cases | Critiqued my design, raised edge cases, laid out options and tradeoffs | Chose the design, rejected the directory approach, decided each edge-case policy |
| Implementation | Answered specific questions; suggested record shapes, check order in `enroll`, promotion loop, status mapping | Wrote the controller, service, DTOs, config; chose `synchronized`, status codes |
| Code review | Reviewed my service and controller, listed findings | Decided what to change |
| `Design.md` | Drafted assumptions; later expanded it after the code was written | Edited and checked it against the code |
| Tests | Generated an initial suite mapped to the acceptance criteria | Reviewed the tests and checked them against 8 deliberate bugs |
| `AI_Usage.md` | Drafted from our conversation history | Edited for accuracy |

## 2. Prompt log

Prompts are paraphrased. Each entry notes the decision and how I verified it.

### E1. Understanding the brief
- **Prompt:** Walked through the brief with AI: the scope (one course or many), what to submit, and what to ask the hiring contact.
- **Response:** Plain-language restatement with a capacity-2 example, confirmation that scope is one offering, and a list of clarifying questions (submission format, starter project, language, rubric file).
- **Decision:** Accepted.
- **Informed:** overall scope and the assumptions in `Design.md`.
- **Verified:** Re-read the seven acceptance criteria against the restatement.

### E2. My first design, critiqued
- **Prompt:** Described my first design (static counter, document database, name and government ID stored, queue position derived from timestamps) and asked whether to proceed.
- **Response:** Flagged the counter as a second source of truth, a race between the duplicate check and the insert, the government ID as unnecessary sensitive data, an extra database against the brief, and timestamp ties.
- **Decision:** **Accepted.** I dropped the counter, the database, the government ID, the name and timestamps. I had also wanted to drop capacity; AI pointed out "full" needs it, so capacity stays as configuration and seats taken is `enrolled.size()`.
- **Informed:** two `LinkedHashSet` fields in `RegistrationService`; `Design.md` assumption 2.

### E3. Edge cases worked through in discussion
We went through these cases together. The policy for each is my decision and is documented in `Design.md`.

| Edge case | Decision |
|---|---|
| Duplicate enroll while enrolled or waitlisted | Rejected with no state change; duplicate check runs before the prerequisite check |
| Duplicate requests arriving at the same time | One lock plus set membership, so only one record can be created |
| Two learners racing for the last seat | Capacity check and insert happen in the same locked block |
| Ineligible learner reaching the front of the queue | Policy is **skip**: ineligible learners are rejected at join, so the head of the waitlist is always eligible and promotion is strict FIFO. If eligibility could change while waiting, the ineligible head would be removed, not retained |
| Dropping a waitlisted learner | Removed from the queue, nobody promoted, queue behind shifts up |
| Repeated drop | `NOT_ENROLLED`, and it must not promote anyone else |
| Drop or status for an unknown learner | `NOT_ENROLLED` / 404, no state change |
| Position reported while the queue changes | Computed inside the lock |
| Missing prerequisite flag | `Boolean` with `@NotNull`, so it cannot silently default to `false` |
| Learner identity | Opaque `learnerId` only; no name or government ID stored |
| Restart or multiple instances | Documented as a limitation |

### E4. Eligibility policy (AI proposal rejected)
- **Prompt:** Asked whether checking prerequisites at both join and promotion is redundant, and how skills would be updated without an endpoint.
- **Response:** Proposed a learner directory holding completed courses, a re-check at promotion, and a skip-but-keep-waiting policy. AI also wrote sample code for it (`LearnerDirectory`, `Offering`, a directory test).
- **Decision:** **Rejected.** It needs seeded data, there is no way to update skills at runtime, and it adds moving parts to a bounded slice. I chose a self-declared `prerequisitesCompleted` flag, accepted only when `true`. 
- **Verified:** Criteria 1 and 4 still hold: a learner with a false flag is in neither list, whether seats are free or not.

### E5. Dependencies
- **Prompt:** Discussed which dependencies to include, in particular a database and Lombok.
- **Response:** Spring Web and Validation only; no database (the brief rules out a new one); skip Lombok since records remove the boilerplate.
- **Decision:** Used Spring Web and Validation, no database.

### E6. Questions while implementing
- **Prompts and responses:**
    - *Collections and locking:* AI compared options (a map, a deque, linked sets) and recommended `LinkedHashSet` for both lists (ordered, O(1) removal from the middle) under one lock that every method takes, including status. **I adopted that structure** and, between `ReentrantLock` and `synchronized`, chose `synchronized`.
    - *Request and response shapes:* AI suggested record shapes (`@NotBlank` learner ID, `@NotNull Boolean` flag, and a response with `position` and `promotedLearnerId`). **I adopted them with changes:** the prerequisite flag follows my own design decision in E4, and I typed `status` as the `EnrollmentResult` enum instead of a string.
    - *Position:* AI's controller snippet used a `position` variable that was never defined. I pointed out it has to come from the service, since the controller does not own the waitlist. AI suggested a separate outcome record; **I kept returning the response DTO from the service.** The coupling is listed as a tradeoff in `Design.md`.
    - *Status codes:* AI suggested 201 for enrolled or waitlisted, 200 or 409 for duplicates, 422 for a failed prerequisite. I used **409** for duplicates. I first used 400 for `PREREQ_NOT_MET`, then changed it to **422** so it is distinguishable from a malformed-request 400.
- **Informed:** `RegistrationService`, `EnrollmentController`, `EnrollRequest`, `EnrollmentResponse`.
- **Verified:** Status table in `Design.md` checked against the controller's `switch`; every service method confirmed `synchronized` and no set is returned.

### E7. Review of my implementation
- **Prompt:** Shared the controller, service, DTOs, enum and `Design.md` and asked for a review.
- **Response:** Confirmed lock coverage, capacity enforcement, duplicate handling and atomic promotion. Raised the findings below.

| Finding | Decision |
|---|---|
| No tests, README or AI record yet | Added tests (E9) and this record (E10); README pending. |
| `Design.md` missing API, invariants, concurrency sections | Acted on, see E8 |
| Doc said duplicates are "idempotent" but controller returns 409 | Used as a design decision |
| 400 shared by failed prerequisite and malformed body | Changed `PREREQ_NOT_MET` to 422 |
| Blank path variable reaches the service | Kept: a blank ID becomes empty after trimming and returns NOT_ENROLLED/404, no state change |
| Service returns a DTO | Kept; listed as a tradeoff |
| Method names `validateAndSave` and `deleteEnrollment` | Kept them |
| IDs are case-sensitive | Documented |

### E8. Design document
- **Prompts:** Early on, asked for assumptions and tradeoffs for the prerequisite and waitlist policy; I adapted the draft into my `Design.md` before writing the code. After the code was written and reviewed, asked AI to fix `Design.md`, which added the service boundary, API and status table, data design, invariants, concurrency approach and limitations. I then asked how to word the 422 change.
- **Decision:** Accepted, then edited.
- **Verified:** Status table against the controller, invariants against the service and tests, concurrency section against the `synchronized` methods.

### E9. Tests
- **Prompt:** Asked for test cases.
- **Response:** AI generated a service test class and a controller test class mapped to the acceptance criteria, including two concurrency tests and an invariants helper.
- **Decision:** Kept, after review.
- **Verified:** Ran ./gradlew test (27 passed), then introduced 8 deliberate bugs; each was caught (section 4).

### E10. This record
- **Prompt:** Asked AI to draft `AI_Usage.md` from our conversation, then to rewrite it with the staged framing above.
- **Decision:** Edited for accuracy against what I actually did.

## 3. Suggestions I rejected or changed

1. Learner directory with a promotion re-check: **rejected** (E4).
2. A separate outcome record returned by the service: **not adopted** (E6).
3. `ReentrantLock`: replaced by `synchronized` (E6).
4. Idempotent 200 for duplicates: changed to 409 (E6).

## 4. Verification evidence

```
./gradlew test
```

Result: 27 tests, 0 failures, 0 skipped (from - build/reports/tests/test/index.html)

### Criteria mapped to tests


| Acceptance criterion | Test(s) |
|---|---|
| 1. Enroll when capacity remains | `enrollsWhenSeatIsAvailable` |
| 2. Waitlist when full, no duplicates | `waitlistsInArrivalOrderWhenCourseIsFull`, `duplicateEnrollWhileEnrolledChangesNothing`, `duplicateEnrollWhileWaitlistedKeepsOriginalPosition`, `concurrentDuplicateRequestsCreateOnlyOneRecord` |
| 3. Drop promotes earliest waitlisted learner | `dropPromotesWaitlistedLearnersInArrivalOrder`, `dropWithEmptyWaitlistFreesTheSeat`, `droppingAWaitlistedLearnerPromotesNobodyAndShiftsTheQueue` |
| 4. Ineligible learner not enrolled or promoted | `prerequisiteNotMetIsRejectedAndTakesNoSeat`, `prerequisiteNotMetIsNotWaitlistedAndNeverPromoted`, `missingPrerequisiteFlagIsTreatedAsNotMet`, controller `prerequisiteNotMetReturns422` |
| 5. Invalid and repeated drops leave state intact | `dropOfUnknownLearnerReturnsNotEnrolledAndChangesNothing`, `repeatedDropDoesNotPromoteAnyoneElse`, `statusOfUnknownLearnerIsNotEnrolled`, controller 400 and 404 tests |
| 6. Concurrency: capacity never exceeded | `concurrentEnrollsNeverExceedCapacity`, `concurrentDuplicateRequestsCreateOnlyOneRecord` |

### Checking the AI-generated tests catch real bugs

Because AI generated the test suite (E9), I checked it by introducing one deliberate bug at a time into `RegistrationService`, running the tests, and reverting (`git checkout -- src/main/java`, then a full `./gradlew test` showed 27 passing).

| Change made to the code | Test expected to fail | Observed |
|---|---|---|
| Remove `synchronized` from `validateAndSave` (ran 5 times, since races can pass by luck) | `concurrentEnrollsNeverExceedCapacity`, `concurrentDuplicateRequestsCreateOnlyOneRecord` | Failed in 2 of 5 runs: the unique-position assertion at `RegistrationServiceTest.java:269` and the duplicate-record assertion at line 288. Passed by luck in the other 3 runs. |
| Change `enrolled.size() < capacity` to `<=` | `waitlistsInArrivalOrderWhenCourseIsFull`, invariants check | Tests fail as expected: a full-course learner got `ENROLLED` instead of `WAITLISTED`; the concurrent capacity check found 6 enrolled for capacity 5. |
| Promote the last waitlisted learner instead of the first | `dropPromotesWaitlistedLearnersInArrivalOrder`, `repeatedDropDoesNotPromoteAnyoneElse` | Test fails as expected: expected `ben`, but got `dev`; the repeated-drop test also found `ben` still waitlisted instead of enrolled. |
| Move the prerequisite check before the duplicate checks | `duplicateEnrollWhileWaitlistedKeepsOriginalPosition` | Test fails as expected: expected `ALREADY_WAITLISTED`, received `PREREQ_NOT_MET` (`RegistrationServiceTest.java:85`). |
| Remove the prerequisite check | the three `prerequisiteNotMet...` tests | All three fail: two expected `PREREQ_NOT_MET` but got `ENROLLED` (lines 100 and 131); the third expected `PREREQ_NOT_MET` but got `WAITLISTED` (line 115). |
| Promote someone when a waitlisted learner drops | `droppingAWaitlistedLearnerPromotesNobodyAndShiftsTheQueue` | Test fails: expected no promoted learner (`null`), but got `chitra` (`RegistrationServiceTest.java:186`). |
| Promote on any drop, even when the learner was not enrolled | `dropOfUnknownLearnerReturnsNotEnrolledAndChangesNothing`, `repeatedDropDoesNotPromoteAnyoneElse` | Both tests fail as expected: the unknown drop promotes `ben` instead of `null`, and the repeated drop promotes `chitra` instead of `null`. |
| Return 400 instead of 422 for `PREREQ_NOT_MET` in the controller | controller `prerequisiteNotMetReturns422` | Test fails as expected: expected HTTP 422, received HTTP 400 (`EnrollmentControllerTest.java:75`). |

Conclusion: All 8 deliberate bugs were caught by at least one test. Seven were caught on every run; removing `synchronized` was caught in 2 of 5 runs, because the concurrency tests depend on thread timing.