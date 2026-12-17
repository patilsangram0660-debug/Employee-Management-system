package com.example.ems.repository;

import com.example.ems.model.Employee;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    /**
     * Search by name or email and optionally filter by department, with paging and sorting.
     * An empty string means "no filter" (the service never passes null).
     */
    @Query("""
            SELECT e FROM Employee e
            WHERE (:search = ''
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(e.email) LIKE LOWER(CONCAT('%', :search, '%')))
              AND (:department = '' OR e.department = :department)
            """)
    Page<Employee> findFiltered(@Param("search") String search,
                                @Param("department") String department,
                                Pageable pageable);

    // Derived queries: Spring Data builds the SQL from the method name
    Optional<Employee> findByEmailIgnoreCase(String email);

    @Query("SELECT DISTINCT e.department FROM Employee e ORDER BY e.department")
    List<String> findDistinctDepartments();
}
