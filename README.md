# Course Waitlist Service

Enrollment, drop and FIFO waitlist promotion for one course offering (Spring Boot, in-memory).

## Requirements
- JDK 21 (the Gradle wrapper downloads Gradle)

## Tech stack
- Java 21 (Gradle toolchain)
- Spring Boot 4.2.1 (Spring Web MVC, Bean Validation)
- JUnit 5, Spring MockMvc
- Gradle (wrapper included, no install needed)

## Run tests
```
./gradlew test          # Windows: gradlew.bat test
```
Report: `build/reports/tests/test/index.html`

## Run the service
```
./gradlew bootRun
```
Capacity is set by `course.capacity` in `src/main/resources/application.yaml` (default 2), or override: `./gradlew bootRun --args='--course.capacity=5'`

## Try it

Start the service first (`./gradlew bootRun`), then run these in a second terminal.

**macOS / Linux / Git Bash (curl):**
```
curl -i -X POST localhost:8080/enrollments -H "Content-Type: application/json" -d '{"learnerId":"asha","prerequisitesCompleted":true}'
curl -i localhost:8080/enrollments/asha
curl -i -X DELETE localhost:8080/enrollments/asha
```

**Windows PowerShell:**
```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/enrollments -ContentType "application/json" -Body '{"learnerId":"asha","prerequisitesCompleted":true}'
Invoke-RestMethod -Uri http://localhost:8080/enrollments/asha
Invoke-RestMethod -Method Delete -Uri http://localhost:8080/enrollments/asha
```
In Windows PowerShell 5.1, 4xx responses (409, 422, 404) appear as errors; the response body is in the error text.

## Docs
- [Design.md](Design.md): API, invariants, policies, concurrency, limitations
- [AI_Usage.md](AI_Usage.md): AI prompts, decisions and verification