## Assumptions

1. **Single offering.** One course offering with a fixed, configurable capacity. Multi-offering and multi-term support are out of scope.
2. **Learner identity.** `learnerId` is unique ID issued by an upstream system and trusted by this service. It is the only key; no name or government ID is stored.
3. **Prerequisite rule.** The caller declares `prerequisitesCompleted` in the enroll request. Only `true` is accepted. This is self-declared and not verified, because verification would need an identity/records integration, which is out of scope.
4. **Ineligible learners are rejected at the door.** A request with `prerequisitesCompleted=false` returns `PREREQ_NOT_MET` and creates no record: the learner is neither enrolled nor waitlisted.
5. **Eligibility is fixed once a learner is accepted.** Because only eligible learners can join the waitlist and the service has no way to change eligibility afterwards, an ineligible learner can never reach the front of the queue. The skip-or-retain question therefore does not arise, and promotion always takes the earliest waitlisted learner (strict FIFO).
6. **Duplicates are idempotent.** Re-enrolling a learner who is already enrolled or waitlisted returns `ALREADY_ENROLLED` / `ALREADY_WAITLISTED` and changes nothing.
7. **Dropping.** Dropping an enrolled learner frees a seat and promotes the head of the waitlist. Dropping a waitlisted learner removes them from the queue and promotes nobody. Dropping someone not present returns `NOT_ENROLLED` and changes nothing.
8. **Promotion is automatic and silent.** There is no notification; learners discover promotion by calling GET.

## Tradeoffs
- Self-declared prerequisites are simple but can be false. A real system would query the learner-records system at join time, and again at promotion if eligibility can change while waiting.
- No re-check at promotion keeps the queue logic trivial and strictly FIFO, at the cost of not handling eligibility changes while waiting.