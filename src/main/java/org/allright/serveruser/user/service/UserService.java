package org.allright.serveruser.user.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.user.domain.LoginHistory;
import org.allright.serveruser.user.dto.request.ChangePasswordRequest;
import org.allright.serveruser.user.dto.response.LoginHistoryResponse;
import org.allright.serveruser.user.dto.response.MyInfoResponse;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.auth.repository.RefreshTokenRepository;
import org.allright.serveruser.user.repository.LoginHistoryRepository;
import org.allright.serveruser.user.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final LoginHistoryRepository loginHistoryRepository;
    private final PasswordEncoder passwordEncoder;

    private final Clock clock;

    @Transactional
    public void changePassword(String employeeNumber, ChangePasswordRequest req) {
        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        // 현재 비밀번호 검증
        if (!passwordEncoder.matches(req.currentPassword(), user.getPassword())) {
            throw new BusinessException(UserErrorCode.INVALID_CURRENT_PASSWORD);
        }

        // 같은 비밀번호로 바꾸는 것을 방지
        if (passwordEncoder.matches(req.newPassword(), user.getPassword())) {
            throw new BusinessException(UserErrorCode.SAME_AS_CURRENT_PASSWORD);
        }

        user.changePassword(passwordEncoder.encode(req.newPassword()), OffsetDateTime.now(clock));

        // 기존 리프레시 토큰 폐기
        refreshTokenRepository.deleteAll(employeeNumber);

        log.info("비밀번호 변경 employeeNumber={}", employeeNumber);
    }

    @Transactional(readOnly = true)
    public MyInfoResponse getMyInfo(String employeeNumber) {
        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        return MyInfoResponse.from(user);
    }

    @Transactional(readOnly = true)
    public List<LoginHistoryResponse> getMyLoginHistories(String employeeNumber) {
        List<LoginHistory> loginHistories = loginHistoryRepository
                .findTop5ByEmployeeNumberOrderByLoggedInAtDesc(employeeNumber);

        return loginHistories.stream()
                .map(LoginHistoryResponse::from)
                .toList();
    }
}
