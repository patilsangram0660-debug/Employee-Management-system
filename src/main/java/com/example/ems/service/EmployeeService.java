package com.example.ems.service;

import com.example.ems.dto.EmployeeStats;
import com.example.ems.dto.PageResponse;
import com.example.ems.exception.DuplicateResourceException;
import com.example.ems.exception.ResourceNotFoundException;
import com.example.ems.model.Employee;
import com.example.ems.repository.EmployeeRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class EmployeeService {

    // Whitelist: never pass user-supplied sort names straight to the database layer
    private static final Set<String> SORTABLE_FIELDS =
            Set.of("id", "name", "email", "department", "jobTitle", "salary", "joiningDate");
    private static final int MAX_PAGE_SIZE = 100;

    private final EmployeeRepository repository;

    // Constructor injection (preferred over field @Autowired)
    public EmployeeService(EmployeeRepository repository) {
        this.repository = repository;
    }

    public PageResponse<Employee> search(String search, String department,
                                         int page, int size, String sortBy, String direction) {
        String searchTerm = search == null ? "" : search.trim();
        String departmentFilter = department == null ? "" : department.trim();

        String sortField = (sortBy != null && SORTABLE_FIELDS.contains(sortBy)) ? sortBy : "id";
        Sort.Direction sortDirection =
                "desc".equalsIgnoreCase(direction) ? Sort.Direction.DESC : Sort.Direction.ASC;

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(sortDirection, sortField));
        return PageResponse.from(repository.findFiltered(searchTerm, departmentFilter, pageable));
    }

    public Employee getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id " + id));
    }

    public Employee create(Employee employee) {
        String email = normalizeEmail(employee.getEmail());
        ensureEmailAvailable(email, null);

        employee.setId(null); // make sure it is always an insert
        employee.setEmail(email);
        employee.setName(clean(employee.getName()));
        employee.setDepartment(clean(employee.getDepartment()));
        employee.setJobTitle(clean(employee.getJobTitle()));
        return repository.save(employee);
    }

    public Employee update(Long id, Employee updated) {
        Employee existing = getById(id);
        String email = normalizeEmail(updated.getEmail());
        ensureEmailAvailable(email, id);

        existing.setName(clean(updated.getName()));
        existing.setEmail(email);
        existing.setDepartment(clean(updated.getDepartment()));
        existing.setJobTitle(clean(updated.getJobTitle()));
        existing.setSalary(updated.getSalary());
        existing.setJoiningDate(updated.getJoiningDate());
        return repository.save(existing);
    }

    public void delete(Long id) {
        repository.delete(getById(id));
    }

    public List<String> getDepartments() {
        return repository.findDistinctDepartments();
    }

    public EmployeeStats getStats() {
        List<Employee> all = repository.findAll();

        BigDecimal total = all.stream()
                .map(Employee::getSalary)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal average = all.isEmpty()
                ? BigDecimal.ZERO
                : total.divide(BigDecimal.valueOf(all.size()), 2, RoundingMode.HALF_UP);
        BigDecimal highest = all.stream()
                .map(Employee::getSalary)
                .max(Comparator.naturalOrder())
                .orElse(BigDecimal.ZERO);
        Map<String, Long> byDepartment = all.stream()
                .collect(Collectors.groupingBy(Employee::getDepartment, TreeMap::new, Collectors.counting()));

        return new EmployeeStats(all.size(), average, total, highest, byDepartment);
    }

    public String exportCsv() {
        StringBuilder csv = new StringBuilder("ID,Name,Email,Department,Job title,Salary,Joining date\n");
        for (Employee e : repository.findAll(Sort.by("id"))) {
            csv.append(e.getId()).append(',')
                    .append(csvCell(e.getName())).append(',')
                    .append(csvCell(e.getEmail())).append(',')
                    .append(csvCell(e.getDepartment())).append(',')
                    .append(csvCell(e.getJobTitle())).append(',')
                    .append(e.getSalary().toPlainString()).append(',')
                    .append(e.getJoiningDate()).append('\n');
        }
        return csv.toString();
    }

    // ---------- helpers ----------

    private void ensureEmailAvailable(String email, Long currentId) {
        repository.findByEmailIgnoreCase(email).ifPresent(existing -> {
            if (!existing.getId().equals(currentId)) {
                throw new DuplicateResourceException("An employee with email " + email + " already exists");
            }
        });
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    private String clean(String value) {
        return value == null ? null : value.trim();
    }

    /**
     * Quotes the value for CSV and neutralises "formula injection": cells starting with
     * = + - @ can run as formulas when the file is opened in Excel.
     */
    private String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String safe = value;
        if (!safe.isEmpty() && "=+-@".indexOf(safe.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
