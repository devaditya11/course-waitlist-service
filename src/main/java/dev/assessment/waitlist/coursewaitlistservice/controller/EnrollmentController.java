package dev.assessment.waitlist.coursewaitlistservice.controller;

import dev.assessment.waitlist.coursewaitlistservice.dto.EnrollRequest;
import dev.assessment.waitlist.coursewaitlistservice.dto.EnrollmentResponse;
import dev.assessment.waitlist.coursewaitlistservice.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/enrollments")
public class EnrollmentController {

    private final RegistrationService service;

    public EnrollmentController(RegistrationService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<EnrollmentResponse> enroll(@Valid @RequestBody EnrollRequest rb){
        EnrollmentResponse response = service.validateAndSave(rb.learnerId(),rb.prerequisitesCompleted());
        HttpStatus status = switch (response.status()) {
            case ENROLLED,WAITLISTED -> HttpStatus.CREATED;
            case ALREADY_ENROLLED, ALREADY_WAITLISTED -> HttpStatus.ALREADY_REPORTED;
            case PREREQ_NOT_MET -> HttpStatus.BAD_REQUEST;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(response);
    }

    @DeleteMapping("/{learnerId}")
    public ResponseEntity<EnrollmentResponse> drop(@PathVariable String learnerId){
        EnrollmentResponse response = service.deleteEnrollment(learnerId);
        HttpStatus status = switch (response.status()) {
            case DROPPED -> HttpStatus.OK;
            case NOT_ENROLLED -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{learnerId}")
    public ResponseEntity<EnrollmentResponse> status(@PathVariable String learnerId){
        EnrollmentResponse response = service.getEnrollmentStatus(learnerId);
        HttpStatus status = switch (response.status()) {
            case ENROLLED, WAITLISTED -> HttpStatus.OK;
            case NOT_ENROLLED -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(response);
    }
}
