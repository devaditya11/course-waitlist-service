package dev.assessment.waitlist.coursewaitlistservice.controller;

import dev.assessment.waitlist.coursewaitlistservice.dto.EnrollmentResponse;
import dev.assessment.waitlist.coursewaitlistservice.service.RegistrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static dev.assessment.waitlist.coursewaitlistservice.model.EnrollmentResult.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks only the HTTP layer: request validation and status-code mapping.
 * The service is mocked, so business rules are covered in RegistrationServiceTest.
 */
@WebMvcTest(EnrollmentController.class)
class EnrollmentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RegistrationService service;

    private static String body(String learnerId, boolean prerequisitesCompleted) {
        return "{\"learnerId\":\"" + learnerId + "\",\"prerequisitesCompleted\":" + prerequisitesCompleted + "}";
    }

    @Test
    void enrolledReturns201() throws Exception {
        when(service.validateAndSave("asha", true))
                .thenReturn(new EnrollmentResponse("asha", ENROLLED, null, null));

        mockMvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(body("asha", true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ENROLLED"));
    }

    @Test
    void waitlistedReturns201WithPosition() throws Exception {
        when(service.validateAndSave("ben", true))
                .thenReturn(new EnrollmentResponse("ben", WAITLISTED, 1, null));

        mockMvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(body("ben", true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITLISTED"))
                .andExpect(jsonPath("$.position").value(1));
    }

    @Test
    void duplicateReturns409() throws Exception {
        when(service.validateAndSave("asha", true))
                .thenReturn(new EnrollmentResponse("asha", ALREADY_ENROLLED, null, null));

        mockMvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(body("asha", true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("ALREADY_ENROLLED"));
    }

    @Test
    void prerequisiteNotMetReturns422() throws Exception {
        when(service.validateAndSave("dev", false))
                .thenReturn(new EnrollmentResponse("dev", PREREQ_NOT_MET, null, null));

        mockMvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(body("dev", false)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value("PREREQ_NOT_MET"));
    }

    @Test
    void blankLearnerIdReturns400AndNeverReachesTheService() throws Exception {
        mockMvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(body("  ", true)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void missingPrerequisiteFlagReturns400AndNeverReachesTheService() throws Exception {
        mockMvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content("{\"learnerId\":\"asha\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void dropReturns200AndReportsPromotedLearner() throws Exception {
        when(service.deleteEnrollment("asha"))
                .thenReturn(new EnrollmentResponse("asha", DROPPED, null, "ben"));

        mockMvc.perform(delete("/enrollments/asha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DROPPED"))
                .andExpect(jsonPath("$.promotedLearnerId").value("ben"));
    }

    @Test
    void dropOfLearnerNotPresentReturns404() throws Exception {
        when(service.deleteEnrollment("ghost"))
                .thenReturn(new EnrollmentResponse("ghost", NOT_ENROLLED, null, null));

        mockMvc.perform(delete("/enrollments/ghost"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("NOT_ENROLLED"));
    }

    @Test
    void statusOfWaitlistedLearnerReturns200WithPosition() throws Exception {
        when(service.getEnrollmentStatus("ben"))
                .thenReturn(new EnrollmentResponse("ben", WAITLISTED, 2, null));

        mockMvc.perform(get("/enrollments/ben"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITLISTED"))
                .andExpect(jsonPath("$.position").value(2));
    }

    @Test
    void statusOfUnknownLearnerReturns404() throws Exception {
        when(service.getEnrollmentStatus("ghost"))
                .thenReturn(new EnrollmentResponse("ghost", NOT_ENROLLED, null, null));

        mockMvc.perform(get("/enrollments/ghost"))
                .andExpect(status().isNotFound());
    }
}
