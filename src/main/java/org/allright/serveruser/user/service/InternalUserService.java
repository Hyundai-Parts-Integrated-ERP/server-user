package org.allright.serveruser.user.service;

import lombok.RequiredArgsConstructor;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.domain.UserStatus;
import org.allright.serveruser.user.dto.response.InternalUserResponse;
import org.allright.serveruser.user.dto.request.InternalUserSearchRequest;
import org.allright.serveruser.user.dto.response.InternalUserNameResponse;
import org.allright.serveruser.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InternalUserService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<InternalUserResponse> getNotificationUsers(InternalUserSearchRequest req) {
        UserStatus status = req.statusOrDefault();

        // 요청으로 tenancyCode 존재 여부 확인
        List<User> users = req.tenancyCode() != null && !req.tenancyCode().isBlank()
                ? userRepository.findByRoleAndTenancyCodeAndStatusOrderByEmployeeNumber(
                        req.role(), req.tenancyCode(), status)
                : userRepository.findByRoleAndStatusOrderByEmployeeNumber(
                        req.role(), status
        );

        return users.stream()
                .map(InternalUserResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InternalUserNameResponse> getUserNames(List<String> employeeNumbers) {
        List<String> distinct = employeeNumbers.stream().distinct().toList();

        return userRepository.findAllByEmployeeNumberIn(distinct).stream()
                .map(InternalUserNameResponse::from)
                .toList();
    }
}
