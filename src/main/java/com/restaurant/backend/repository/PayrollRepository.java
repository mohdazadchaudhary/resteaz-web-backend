package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Payroll;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PayrollRepository extends JpaRepository<Payroll, Long> {

    Optional<Payroll> findByEmployeeIdAndPayrollMonth(Long employeeId, String payrollMonth);

    boolean existsByEmployeeIdAndPayrollMonth(Long employeeId, String payrollMonth);

    @Query("""
            select payroll from Payroll payroll
            join fetch payroll.employee
            where payroll.payrollMonth = :month
            order by payroll.employee.name
            """)
    List<Payroll> findByPayrollMonthWithEmployee(@Param("month") String month);

    @Query("""
            select payroll from Payroll payroll
            join fetch payroll.employee
            order by payroll.payrollMonth desc, payroll.employee.name
            """)
    List<Payroll> findAllWithEmployee();
}
