package com.example.ems.config;

import com.example.ems.model.Employee;
import com.example.ems.repository.EmployeeRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Seeds sample rows on startup so the dashboard is not empty during a demo.
 */
@Configuration
public class DataLoader {

    @Bean
    CommandLineRunner seedData(EmployeeRepository repository) {
        return args -> {
            if (repository.count() > 0) {
                return;
            }
            repository.saveAll(List.of(
                    employee("Aarav Sharma", "aarav.sharma@example.com", "Engineering", "Senior Software Engineer", 1850000, "2021-06-14"),
                    employee("Priya Patel", "priya.patel@example.com", "Engineering", "Backend Developer", 1200000, "2023-02-01"),
                    employee("Vikram Singh", "vikram.singh@example.com", "Engineering", "Engineering Manager", 2800000, "2019-03-04"),
                    employee("Rahul Deshmukh", "rahul.deshmukh@example.com", "Engineering", "QA Engineer", 850000, "2024-10-14"),
                    employee("Ananya Iyer", "ananya.iyer@example.com", "Design", "Product Designer", 1400000, "2022-01-17"),
                    employee("Meera Joshi", "meera.joshi@example.com", "Design", "UX Researcher", 1250000, "2024-04-08"),
                    employee("Rohan Mehta", "rohan.mehta@example.com", "Finance", "Financial Analyst", 950000, "2022-09-12"),
                    employee("Divya Reddy", "divya.reddy@example.com", "Finance", "Finance Controller", 2200000, "2018-05-21"),
                    employee("Sneha Kulkarni", "sneha.kulkarni@example.com", "HR", "HR Business Partner", 1100000, "2020-11-23"),
                    employee("Neha Gupta", "neha.gupta@example.com", "HR", "Talent Acquisition Lead", 1300000, "2022-06-06"),
                    employee("Arjun Nair", "arjun.nair@example.com", "Sales", "Account Executive", 1000000, "2023-07-10"),
                    employee("Karan Malhotra", "karan.malhotra@example.com", "Sales", "Sales Manager", 1900000, "2020-08-31")
            ));
        };
    }

    private Employee employee(String name, String email, String department,
                              String jobTitle, long salary, String joiningDate) {
        return new Employee(name, email, department, jobTitle,
                BigDecimal.valueOf(salary), LocalDate.parse(joiningDate));
    }
}
