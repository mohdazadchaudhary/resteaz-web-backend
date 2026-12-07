package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Employee;
import com.restaurant.backend.entity.EmployeeStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    List<Employee> findByStatusOrderByNameAsc(EmployeeStatus status);

    List<Employee> findAllByOrderByNameAsc();

    Optional<Employee> findByEmployeeCode(String employeeCode);
}
