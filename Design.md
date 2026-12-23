# Design Specification: Course Waitlist Service

## 1. Purpose and service boundary

A small service that manages enrollment, dropping and FIFO waitlist promotion for **one course offering**.

**In scope:** enroll, drop, status lookup, capacity enforcement, waitlist promotion.

**Out of scope:** course catalog, multiple offerings or terms, payments, authentication or identity integration, verifying prerequisites, notifications, persistence, a frontend.

**Owned elsewhere (assumed):** learner identity and prerequisite records belong to an upstream system. This service trusts what the caller sends.

## 2. API design

Base path: `/enrollments`

| Method | Path | Body | Purpose |
|---|---|---|---|
| POST | `/enrollments` | `{ "learnerId": "L-1001", "prerequisitesCompleted": true }` | Enroll, or join the waitlist if the course is full |
| DELETE | `/enrollments/{learnerId}` | none | Drop an enrolled or waitlisted learner |
| GET | `/enrollments/{learnerId}` | none | Current status and waitlist position |

Response body (all endpoints):

```json
{ "learnerId": "L-1001", "status": "WAITLISTED", "position": 2, "promotedLearnerId": null }
```

- `position` is set only when the learner is waitlisted (1 = next in line). It is `null` otherwise.
- `promotedLearnerId` is set only on a DELETE that promoted someone. It is `null` otherwise.

### Outcomes and HTTP status codes

| Endpoint | Status value | HTTP | Meaning |
|---|---|---|---|
| POST | `ENROLLED` | 201 | Seat granted |
| POST | `WAITLISTED` | 201 | Course full, added to the end of the waitlist |
| POST | `ALREADY_ENROLLED` | 409 | Duplicate request, no state change |
| POST | `ALREADY_WAITLISTED` | 409 | Duplicate request, no state change, current position returned |
| POST | `PREREQ_NOT_MET` | 422 | Request is well-formed but the learner declared the prerequisite not completed. Rejected, learner is in neither list |
| POST | (blank `learnerId` or missing flag) | 400 | Malformed request, rejected by bean validation before reaching the service |
| DELETE | `DROPPED` | 200 | Learner removed, head of waitlist promoted if a seat opened |
| DELETE | `NOT_ENROLLED` | 404 | Learner is in neither list (covers repeated drops), no state change |
| GET | `ENROLLED` / `WAITLISTED` | 200 | Current state |
| GET | `NOT_ENROLLED` | 404 | Learner is in neither list |

Note: a malformed request (blank `learnerId` or missing flag) returns 400 from bean validation, while a well-formed request that fails the prerequisite rule returns 422. This lets clients tell "fix your request" apart from "you are not eligible".

## 3. Data design

State is held in memory, in two insertion-ordered sets inside `RegistrationService`:

- `enrolled`: `LinkedHashSet<String>` of learners holding a seat
- `waitlist`: `LinkedHashSet<String>` of waiting learners in arrival order

`learnerId` is the only key. Sets give uniqueness for free, and `LinkedHashSet` keeps arrival order while allowing O(1) removal from the middle (needed when a waitlisted learner drops).

Capacity is configuration (`course.capacity`) and must be greater than zero, otherwise the service fails at startup. There is no separate counter: seats taken is always `enrolled.size()`, so there is no second source of truth that can drift.

## 4. Invariants

These must hold after every operation:

1. `enrolled.size() <= capacity`
2. A learner is never in both `enrolled` and `waitlist`
3. A learner appears at most once in either set
4. A learner who declared `prerequisitesCompleted=false` is in neither set
5. `waitlist` is non-empty only if `enrolled.size() == capacity`

## 5. Rules

### Enroll
Checks run in this order and stop at the first match:
1. Already enrolled returns `ALREADY_ENROLLED`
2. Already waitlisted returns `ALREADY_WAITLISTED`
3. Prerequisite flag not `true` returns `PREREQ_NOT_MET`
4. Seat available: add to `enrolled`, return `ENROLLED`
5. Otherwise add to the end of `waitlist`, return `WAITLISTED` with its position

Duplicate checks come before the prerequisite check, so a repeated request never changes state, whatever flag it carries.

### Drop
- **Enrolled learner:** remove them, then promote the learner at the head of the waitlist into `enrolled` (if any). The response reports the promoted learner.
- **Waitlisted learner:** remove them from the waitlist. No seat opened, so nobody is promoted. Learners behind them move up one position.
- **Anyone else:** `NOT_ENROLLED`, nothing changes.

### Waitlist promotion
Promotion is strict FIFO: the earliest waitlisted learner gets the seat. It is automatic and happens inside the drop operation. There is no notification, so learners find out by calling GET.

## 6. Concurrency approach

Every method that reads or changes either set (`enroll`, `drop`, `status`) is `synchronized` on the service instance, so all of them share a single lock.

- One lock covers both sets because the invariants span both of them (for example, a promotion removes from one and adds to the other, and must look like one step).
- The capacity check and the insert happen in the same locked block, so two concurrent requests cannot both take the last seat.
- Status reads are locked too, so they never see a half-finished promotion.
- Waitlist position is computed inside the lock, so it is consistent with the change it reports.
- The sets are never returned to callers.

Duplicate detection relies on the same lock plus set membership, not on a separate check-then-insert, so identical concurrent requests cannot create two records.

Verified by a concurrency test: many threads enroll different learners against a small capacity, then the test asserts the invariants above.

## 7. Assumptions

1. **Single offering.** One offering with fixed, configurable capacity.
2. **Learner identity.** `learnerId` is an opaque, unique ID issued by an upstream system and trusted by this service. It is the only identifier stored; no name or government ID is stored. IDs are compared exactly after trimming surrounding whitespace, so `asha` and `Asha` are different learners.
3. **Prerequisite rule.** The caller declares `prerequisitesCompleted` in the enroll request, and only `true` is accepted. The declaration is self-declared and not verified, because verification would need an upstream records integration, which is out of scope.
4. **Ineligible learners are rejected at the door.** A learner with `prerequisitesCompleted=false` gets `PREREQ_NOT_MET` and no record is created. They are neither enrolled nor waitlisted, even when seats are free.
5. **Skip-or-retain policy: ineligible learners are skipped, by rejection at join.** Eligibility is checked once, when the learner asks to enroll. A learner with `prerequisitesCompleted=false` is never added to the waitlist, and eligibility cannot change afterwards, so every waitlisted learner is eligible and promotion is strict FIFO (the earliest waitlisted learner always gets the seat). If eligibility could change while waiting (for example, verified prerequisites), the same **skip** policy would apply at promotion: an ineligible learner at the head would be removed from the waitlist, not retained, and the next eligible learner promoted.
6. **Duplicates are rejected, not repeated.** A repeat enroll for a learner who is already enrolled or waitlisted returns `ALREADY_ENROLLED` or `ALREADY_WAITLISTED` (HTTP 409) and changes nothing.
7. **Dropping a waitlisted learner promotes nobody.**
8. **Promotion is automatic and silent.** No notification is sent.

## 8. Tradeoffs

- **Self-declared prerequisites** are simple but can be false. A real system would check a learner-records system at join time, and again at promotion if eligibility can change while waiting. That would also make the skip-or-retain policy relevant.
- **No re-check at promotion** keeps the queue logic trivial and strictly FIFO, at the cost of ignoring eligibility changes while waiting.
- **One coarse lock** is the simplest way to keep both sets consistent. Throughput is limited, but the operations are tiny and in-memory.
- **In-memory state** keeps the exercise runnable with no setup, at the cost of losing everything on restart.
- **Service returns the response DTO.** This keeps the service and controller thin, but ties the service to the API shape. A larger service would return an internal outcome type and map it in the controller.

## 9. Limitations and follow-up risks

- State is lost on restart, and a second instance would have its own separate state. A persistent, multi-instance version would need a unique constraint on `learnerId` and a transaction or row lock around the capacity check.
- The lock is per instance, so it does not protect against concurrent requests across instances.
- Waitlist position is found by walking the list, which is O(n). That is fine at this scale.
- Learners are not notified of promotion and must poll GET.
- Prerequisites cannot be verified, so a learner can enroll by claiming they met them.
- IDs are case-sensitive, and the service does not validate their format.