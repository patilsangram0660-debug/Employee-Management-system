package com.example.ems;

import com.example.ems.dto.EmployeeStats;
import com.example.ems.exception.DuplicateResourceException;
import com.example.ems.exception.ResourceNotFoundException;
import com.example.ems.model.Employee;
import com.example.ems.repository.EmployeeRepository;
import com.example.ems.service.EmployeeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests: the repository is mocked, so only the service logic is tested (fast, no Spring context).
 */
@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock
    private EmployeeRepository repository;

    @InjectMocks
    private EmployeeService service;

    private Employee employee(String email, String salary) {
        return new Employee("Test", email, "IT", "Engineer",
                new BigDecimal(salary), LocalDate.of(2023, 1, 15));
    }

    @Test
    void getById_whenMissing_throwsNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getById(99L));
    }

    @Test
    void create_withExistingEmail_throwsDuplicateAndDoesNotSave() {
        Employee existing = employee("a@example.com", "1000");
        existing.setId(1L);
        when(repository.findByEmailIgnoreCase("a@example.com")).thenReturn(Optional.of(existing));

        assertThrows(DuplicateResourceException.class,
                () -> service.create(employee("A@Example.com", "2000")));
        verify(repository, never()).save(any(Employee.class));
    }

    @Test
    void create_trimsAndLowercasesEmail() {
        when(repository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(repository.save(any(Employee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Employee saved = service.create(employee("  Bob@Example.COM ", "1000"));

        assertEquals("bob@example.com", saved.getEmail());
    }

    @Test
    void search_sanitisesPagingAndSortInput() {
        when(repository.findFiltered(anyString(), anyString(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.<Employee>of()));

        service.search(null, null, -5, 1000, "password; drop table", "sideways");

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findFiltered(eq(""), eq(""), captor.capture());
        Pageable pageable = captor.getValue();

        assertEquals(0, pageable.getPageNumber());
        assertEquals(100, pageable.getPageSize());
        assertNotNull(pageable.getSort().getOrderFor("id"));
        assertEquals(Sort.Direction.ASC, pageable.getSort().getOrderFor("id").getDirection());
    }

    @Test
    void stats_withNoEmployees_returnsZeros() {
        when(repository.findAll()).thenReturn(List.of());

        EmployeeStats stats = service.getStats();

        assertEquals(0, stats.totalEmployees());
        assertEquals(0, stats.averageSalary().compareTo(BigDecimal.ZERO));
        assertEquals(0, stats.totalPayroll().compareTo(BigDecimal.ZERO));
        assertEquals(0, stats.highestSalary().compareTo(BigDecimal.ZERO));
    }

    @Test
    void stats_calculatesAverageTotalAndHighest() {
        when(repository.findAll()).thenReturn(List.of(
                employee("a@example.com", "1000"),
                employee("b@example.com", "3000")));

        EmployeeStats stats = service.getStats();

        assertEquals(2, stats.totalEmployees());
        assertEquals(0, stats.averageSalary().compareTo(new BigDecimal("2000")));
        assertEquals(0, stats.totalPayroll().compareTo(new BigDecimal("4000")));
        assertEquals(0, stats.highestSalary().compareTo(new BigDecimal("3000")));
        assertEquals(2L, stats.departmentBreakdown().get("IT"));
    }
}
