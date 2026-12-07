package com.restaurant.backend.repository;

import com.restaurant.backend.entity.SalaryAdvance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SalaryAdvanceRepository extends JpaRepository<SalaryAdvance, Long> {

    List<SalaryAdvance> findByEmployeeIdAndRecoveredFalse(Long employeeId);

    List<SalaryAdvance> findByEmployeeIdOrderByAdvanceDateDesc(Long employeeId);

    List<SalaryAdvance> findAllByOrderByAdvanceDateDesc();

    List<SalaryAdvance> findByRecoveredFalse();
}
