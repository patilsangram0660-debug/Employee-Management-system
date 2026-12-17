package com.example.ems.dto;

import java.math.BigDecimal;
import java.util.Map;

public record EmployeeStats(
        long totalEmployees,
        BigDecimal averageSalary,
        BigDecimal totalPayroll,
        BigDecimal highestSalary,
        Map<String, Long> departmentBreakdown) {
}
