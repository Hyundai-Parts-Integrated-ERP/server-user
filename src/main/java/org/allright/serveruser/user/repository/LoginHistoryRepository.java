package org.allright.serveruser.user.repository;

import org.allright.serveruser.user.domain.LoginHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoginHistoryRepository extends JpaRepository<LoginHistory, Long> {
    List<LoginHistory> findTop5ByEmployeeNumberOrderByLoggedInAtDesc(String employeeNumber);
}
