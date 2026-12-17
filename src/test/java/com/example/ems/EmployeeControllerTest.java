package com.example.ems;

import com.example.ems.model.Employee;
import com.example.ems.repository.EmployeeRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests: the full stack (controller, service, repository, H2) runs for real.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EmployeeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EmployeeRepository repository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    private Employee build(String name, String email, String department, String salary) {
        return new Employee(name, email, department, "Engineer",
                new BigDecimal(salary), LocalDate.of(2023, 1, 15));
    }

    private Employee save(String name, String email, String department, String salary) {
        return repository.save(build(name, email, department, salary));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    // ---------- create ----------

    @Test
    void createEmployee_returns201_andNormalisesEmail() throws Exception {
        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(build("Test User", "Test@Example.com", "QA", "50000"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").value("Test User"))
                .andExpect(jsonPath("$.email").value("test@example.com"));
    }

    @Test
    void createEmployee_withInvalidEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(build("Bad Email", "not-an-email", "QA", "50000"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Email must be valid")));
    }

    @Test
    void createEmployee_withFutureJoiningDate_returns400() throws Exception {
        Employee future = new Employee("Future", "future@example.com", "IT", "Developer",
                new BigDecimal("1000"), LocalDate.now().plusDays(5));

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(future)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("future")));
    }

    @Test
    void createEmployee_withDuplicateEmail_returns409() throws Exception {
        save("First", "dup@example.com", "IT", "1000");

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(build("Second", "DUP@example.com", "IT", "2000"))))
                .andExpect(status().isConflict());
    }

    // ---------- read: paging, search, filter, sort ----------

    @Test
    void search_returnsPagedResults() throws Exception {
        save("A", "a@example.com", "IT", "1000");
        save("B", "b@example.com", "IT", "2000");
        save("C", "c@example.com", "IT", "3000");

        mockMvc.perform(get("/api/employees").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void search_filtersByNameOrEmail() throws Exception {
        save("Alice", "alice@example.com", "IT", "1000");
        save("Bob", "bob@example.com", "IT", "2000");

        mockMvc.perform(get("/api/employees").param("search", "ali"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name").value("Alice"));
    }

    @Test
    void search_filtersByDepartment() throws Exception {
        save("Alice", "alice@example.com", "IT", "1000");
        save("Bob", "bob@example.com", "HR", "2000");

        mockMvc.perform(get("/api/employees").param("department", "HR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name").value("Bob"));
    }

    @Test
    void search_sortsBySalaryDescending() throws Exception {
        save("Low", "low@example.com", "IT", "1000");
        save("High", "high@example.com", "IT", "3000");
        save("Mid", "mid@example.com", "IT", "2000");

        mockMvc.perform(get("/api/employees")
                        .param("sortBy", "salary")
                        .param("direction", "desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("High"))
                .andExpect(jsonPath("$.content[2].name").value("Low"));
    }

    @Test
    void search_withUnknownSortField_fallsBackInsteadOfFailing() throws Exception {
        save("Alice", "alice@example.com", "IT", "1000");

        mockMvc.perform(get("/api/employees").param("sortBy", "password"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void getById_whenMissing_returns404() throws Exception {
        mockMvc.perform(get("/api/employees/9999"))
                .andExpect(status().isNotFound());
    }

    // ---------- update and delete ----------

    @Test
    void updateAndDelete_workEndToEnd() throws Exception {
        Employee saved = save("Old", "old@example.com", "IT", "1000");

        mockMvc.perform(put("/api/employees/" + saved.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(build("New", "new@example.com", "HR", "2000"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New"))
                .andExpect(jsonPath("$.department").value("HR"));

        mockMvc.perform(delete("/api/employees/" + saved.getId()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/employees/" + saved.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void update_toAnotherEmployeesEmail_returns409() throws Exception {
        save("Taken", "taken@example.com", "IT", "1000");
        Employee other = save("Other", "other@example.com", "IT", "2000");

        mockMvc.perform(put("/api/employees/" + other.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(build("Other", "taken@example.com", "IT", "2000"))))
                .andExpect(status().isConflict());
    }

    @Test
    void update_keepingOwnEmail_isAllowed() throws Exception {
        Employee saved = save("Same", "same@example.com", "IT", "1000");

        mockMvc.perform(put("/api/employees/" + saved.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(build("Same Renamed", "same@example.com", "IT", "1500"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Same Renamed"));
    }

    // ---------- stats, departments, export ----------

    @Test
    void stats_returnsTotalsAndDepartmentBreakdown() throws Exception {
        save("A", "a@example.com", "IT", "1000");
        save("B", "b@example.com", "IT", "3000");
        save("C", "c@example.com", "HR", "2000");

        mockMvc.perform(get("/api/employees/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEmployees").value(3))
                .andExpect(jsonPath("$.averageSalary").value(2000.0))
                .andExpect(jsonPath("$.totalPayroll").value(6000.0))
                .andExpect(jsonPath("$.highestSalary").value(3000.0))
                .andExpect(jsonPath("$.departmentBreakdown.IT").value(2))
                .andExpect(jsonPath("$.departmentBreakdown.HR").value(1));
    }

    @Test
    void departments_returnsDistinctSortedNames() throws Exception {
        save("A", "a@example.com", "IT", "1000");
        save("B", "b@example.com", "IT", "2000");
        save("C", "c@example.com", "HR", "3000");

        mockMvc.perform(get("/api/employees/departments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0]").value("HR"))
                .andExpect(jsonPath("$[1]").value("IT"));
    }

    @Test
    void export_returnsCsvWithHeaderAndRows() throws Exception {
        save("Alice", "alice@example.com", "IT", "1000");

        mockMvc.perform(get("/api/employees/export"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ID,Name,Email,Department,Job title,Salary,Joining date")))
                .andExpect(content().string(containsString("\"Alice\"")));
    }
}
