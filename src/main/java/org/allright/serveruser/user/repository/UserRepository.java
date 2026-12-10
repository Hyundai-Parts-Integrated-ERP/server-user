package org.allright.serveruser.user.repository;

import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.domain.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    Optional<User> findByEmployeeNumber(String employeeNumber);
    boolean existsByEmployeeNumber(String employeeNumber);
    boolean existsByEmail(String email);

    List<User> findByRoleAndStatusOrderByEmployeeNumber(Role role, UserStatus status);
    List<User> findByRoleAndTenancyCodeAndStatusOrderByEmployeeNumber(
            Role role, String tenancyCode, UserStatus status);

    List<User> findAllByEmployeeNumberIn(Collection<String> employeeNumbers);
}
