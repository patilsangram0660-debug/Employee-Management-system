# PeopleDesk: Employee Management System

![CI](https://github.com/<patilsangram0660-debug>/employee-management-system/actions/workflows/ci.yml/badge.svg)

A full stack Java application for managing employees. It has a Spring Boot REST API with validation, paging, search and analytics, and a responsive dashboard frontend with dark mode. It is small enough to explain end to end in an interview, and structured like a real project.



## Features

**Dashboard**
- Live headcount, average salary, total payroll and highest salary
- Team ribbon: one bar split by department. Click a segment to filter the directory
- Search by name or email, filter by department, sort by any column, paginate
- Add, edit and delete in dialogs, with server-side error messages shown in the form
- Export the full directory to CSV
- Light and dark theme (remembers your choice), keyboard accessible, reduced-motion friendly

**API**
- CRUD plus search, department filter, sorting and paging in one endpoint
- Bean Validation (required fields, valid email, positive salary, joining date not in the future)
- Unique email check, case-insensitive (`409 Conflict`)
- Consistent JSON errors from a global exception handler
- Stats endpoint, departments endpoint, CSV export
- Interactive API docs with Swagger UI

**Engineering**
- Layered architecture: controller, service, repository
- Integration tests (MockMvc) and unit tests (Mockito)
- Dockerfile (multi-stage build) and GitHub Actions CI

## Tech stack

| Layer       | Technology                                          |
|-------------|-----------------------------------------------------|
| Frontend    | HTML, CSS, vanilla JavaScript (no build step)       |
| Backend     | Java 17, Spring Boot 3.3, Spring MVC                |
| Persistence | Spring Data JPA (Hibernate), H2 in-memory database |
| Validation  | Jakarta Bean Validation                             |
| API docs    | springdoc-openapi (Swagger UI)                      |
| Testing     | JUnit 5, Mockito, MockMvc                           |
| Build / CI  | Maven, Docker, GitHub Actions                       |

## Architecture

```
Browser (HTML / CSS / JS)
        |  HTTP + JSON
        v
Controller  ->  Service  ->  Repository  ->  H2 database
(REST layer)   (business)    (Spring Data JPA)
```

```
src/main/java/com/example/ems
├── EmployeeManagementApplication.java
├── controller/EmployeeController.java    REST endpoints
├── service/EmployeeService.java          business rules, stats, CSV
├── repository/EmployeeRepository.java    JPQL query + derived queries
├── model/Employee.java                   JPA entity + validation rules
├── dto/                                  PageResponse, EmployeeStats
├── exception/                            custom exceptions + global handler
└── config/                               seed data, OpenAPI info
src/main/resources/static                 frontend (index.html, style.css, app.js)
src/test/java/com/example/ems             integration and unit tests
```

## Getting started

**Prerequisites:** JDK 17+ and Maven 3.8+

```bash
git clone https://github.com/<patilsangram0660-debug>/employee-management-system.git
cd employee-management-system
mvn spring-boot:run
```

Open:

- App: http://localhost:8081
- Swagger UI: http://localhost:8081/swagger-ui.html
- H2 console: http://localhost:8081/h2-console (JDBC URL `jdbc:h2:mem:emsdb`, user `sa`, empty password)

The default port is `8081`. To use another port, set the `PORT` environment variable:

```bash
# macOS / Linux
PORT=9000 mvn spring-boot:run

# Windows PowerShell
$env:PORT=9000; mvn spring-boot:run
```

Run the tests:

```bash
mvn test
```

### Run with Docker

```bash
docker build -t peopledesk .
docker run -p 8080:8080 peopledesk
```

Then open http://localhost:8080.

## REST API

| Method | Endpoint                    | Description                                   | Success |
|--------|-----------------------------|-----------------------------------------------|---------|
| GET    | `/api/employees`            | Search, filter, sort and page employees       | 200     |
| GET    | `/api/employees/stats`      | Headcount, payroll and department breakdown   | 200     |
| GET    | `/api/employees/departments`| Distinct department names                     | 200     |
| GET    | `/api/employees/export`     | Download all employees as CSV                 | 200     |
| GET    | `/api/employees/{id}`       | Get one employee                              | 200     |
| POST   | `/api/employees`            | Create an employee                            | 201     |
| PUT    | `/api/employees/{id}`       | Update an employee                            | 200     |
| DELETE | `/api/employees/{id}`       | Delete an employee                            | 204     |

Query parameters for `GET /api/employees`:

| Parameter    | Default | Notes                                                                   |
|--------------|---------|-------------------------------------------------------------------------|
| `search`     | empty   | Matches name or email, case-insensitive                                 |
| `department` | empty   | Exact department name                                                   |
| `page`       | `0`     | Zero-based page index                                                   |
| `size`       | `8`     | Capped at 100                                                           |
| `sortBy`     | `id`    | One of `id`, `name`, `email`, `department`, `jobTitle`, `salary`, `joiningDate` (anything else falls back to `id`) |
| `direction`  | `asc`   | `asc` or `desc`                                                         |

Example request body:

```json
{
  "name": "Aarav Sharma",
  "email": "aarav.sharma@example.com",
  "department": "Engineering",
  "jobTitle": "Senior Software Engineer",
  "salary": 1850000,
  "joiningDate": "2021-06-14"
}
```

Example error (`400`):

```json
{
  "timestamp": "2026-12-09T12:30:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Email must be valid"
}
```

## Design decisions (interview talking points)

- **Layered architecture** keeps HTTP concerns, business rules and data access separate, so each layer is easy to test.
- **Constructor injection** instead of field `@Autowired`: dependencies are explicit, final and easy to mock.
- **Bean Validation** on the entity plus `@Valid` in the controller rejects bad input before it reaches the database.
- **`@RestControllerAdvice`** returns consistent JSON errors with the right status codes (400, 404, 409) in one place.
- **`BigDecimal` for salary**, not `double`, because floating point is unsafe for money.
- **Sort field whitelist and page size cap** stop clients from passing arbitrary values into the query layer.
- **Duplicate emails are checked in the service and enforced by a unique database constraint**, so a race between two requests still cannot create a duplicate.
- **`PageResponse` DTO** gives paged results a stable JSON shape instead of exposing Spring's `PageImpl`.
- **CSV export neutralises formula injection** (cells starting with `=`, `+`, `-`, `@`).
- **Frontend builds the DOM with `textContent`**, never `innerHTML`, to prevent XSS from user-entered data.
- **H2 in-memory database** means zero setup for reviewers. Changing the datasource URL and driver is enough to move to MySQL or PostgreSQL.

## Possible improvements

- Spring Security with JWT login and role-based access (admin and viewer)
- Separate request and response DTOs with MapStruct instead of exposing the entity
- MySQL or PostgreSQL with Flyway migrations and Docker Compose
- Compute statistics with SQL aggregate queries instead of in memory
- Deploy to a cloud host and add the live link here

## Currency

Salaries are displayed in INR. To change this, edit the `Intl.NumberFormat` call at the top of `app.js` and the salary label in `index.html`.

## License

MIT. See [LICENSE](LICENSE).
