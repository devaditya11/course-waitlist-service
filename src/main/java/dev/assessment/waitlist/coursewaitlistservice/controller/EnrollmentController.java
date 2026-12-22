package dev.assessment.waitlist.coursewaitlistservice.controller;

import dev.assessment.waitlist.coursewaitlistservice.dto.EnrollRequest;
import dev.assessment.waitlist.coursewaitlistservice.dto.EnrollmentResponse;
import dev.assessment.waitlist.coursewaitlistservice.service.RegistrationService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/enrollments")
public class EnrollmentController {

    private static final Logger logger = LoggerFactory.getLogger(EnrollmentController.class);
    private final RegistrationService service;

    public EnrollmentController(RegistrationService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<EnrollmentResponse> enroll(@Valid @RequestBody EnrollRequest rb){
        EnrollmentResponse response = service.validateAndSave(rb.learnerId().strip(), rb.prerequisitesCompleted());
        logger.info("Enrollment request for learner {} resulted in status {}", response.learnerId(), response.status());

        HttpStatus status = switch (response.status()) {
            case ENROLLED,WAITLISTED -> HttpStatus.CREATED;
            case ALREADY_ENROLLED, ALREADY_WAITLISTED -> HttpStatus.CONFLICT;
            case PREREQ_NOT_MET -> HttpStatus.UNPROCESSABLE_CONTENT;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(response);
    }

    @DeleteMapping("/{learnerId}")
    public ResponseEntity<EnrollmentResponse> drop(@PathVariable String learnerId){
        EnrollmentResponse response = service.deleteEnrollment(learnerId.strip());
        logger.info("Drop request for learner {} resulted in status {}", response.learnerId(), response.status());
        HttpStatus status = switch (response.status()) {
            case DROPPED -> HttpStatus.OK;
            case NOT_ENROLLED -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{learnerId}")
    public ResponseEntity<EnrollmentResponse> status(@PathVariable String learnerId){
        EnrollmentResponse response = service.getEnrollmentStatus(learnerId.strip());
        logger.info("Status request for learner {} returned status {}", response.learnerId(), response.status());
        HttpStatus status = switch (response.status()) {
            case ENROLLED, WAITLISTED -> HttpStatus.OK;
            case NOT_ENROLLED -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(response);
    }
}
