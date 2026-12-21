package org.allright.serveruser.user.service;

import org.allright.serveruser.user.domain.*;
import org.allright.serveruser.user.dto.response.InternalUserNameResponse;
import org.allright.serveruser.user.dto.response.InternalUserResponse;
import org.allright.serveruser.user.dto.request.InternalUserSearchRequest;
import org.allright.serveruser.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class InternalUserServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private InternalUserService internalUserService;

    private User hqManager() {
        return User.builder()
                .employeeNumber("HQ001").name("김영희").encodedPassword("encoded")
                .tenancyType(TenancyType.HQ).tenancyCode("HQ").tenancyName("HQ")
                .role(Role.HQ_MANAGER).workContext(WorkContext.DESK)
                .status(UserStatus.ACTIVE)
                .build();
    }

    private User branchManager() {
        return User.builder()
                .employeeNumber("BR001").name("이상철").encodedPassword("encoded")
                .tenancyType(TenancyType.BRANCH).tenancyCode("WH-BR-001").tenancyName("서울 강남지점")
                .role(Role.BRANCH_MANAGER).workContext(WorkContext.DESK)
                .status(UserStatus.ACTIVE)
                .build();
    }

    @Test
    @DisplayName("tenancyCode가 있으면 역할·지점·상태로 조회한다")
    void 지점_조건_조회() {
        given(userRepository.findByRoleAndTenancyCodeAndStatusOrderByEmployeeNumber(
                Role.BRANCH_MANAGER, "WH-BR-001", UserStatus.ACTIVE))
                .willReturn(List.of(branchManager()));

        List<InternalUserResponse> result = internalUserService.getNotificationUsers(
                new InternalUserSearchRequest(Role.BRANCH_MANAGER, "WH-BR-001", UserStatus.ACTIVE));

        assertThat(result).extracting(InternalUserResponse::employeeNumber).containsExactly("BR001");
        assertThat(result.get(0).tenancyCode()).isEqualTo("WH-BR-001");
        verify(userRepository, never()).findByRoleAndStatusOrderByEmployeeNumber(any(), any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("tenancyCode가 없거나 공백이면 지점 조건 없이 역할·상태로 조회한다")
    void 지점_조건_없음(String tenancyCode) {
        given(userRepository.findByRoleAndStatusOrderByEmployeeNumber(Role.HQ_MANAGER, UserStatus.ACTIVE))
                .willReturn(List.of(hqManager()));

        List<InternalUserResponse> result = internalUserService.getNotificationUsers(
                new InternalUserSearchRequest(Role.HQ_MANAGER, tenancyCode, UserStatus.ACTIVE));

        assertThat(result).extracting(InternalUserResponse::employeeNumber).containsExactly("HQ001");
        verify(userRepository, never())
                .findByRoleAndTenancyCodeAndStatusOrderByEmployeeNumber(any(), any(), any());
    }

    @Test
    @DisplayName("status가 없으면 ACTIVE로 조회한다")
    void 기본_상태_ACTIVE() {
        given(userRepository.findByRoleAndStatusOrderByEmployeeNumber(Role.HQ_MANAGER, UserStatus.ACTIVE))
                .willReturn(List.of());

        internalUserService.getNotificationUsers(
                new InternalUserSearchRequest(Role.HQ_MANAGER, null, null));

        verify(userRepository).findByRoleAndStatusOrderByEmployeeNumber(Role.HQ_MANAGER, UserStatus.ACTIVE);
    }

    @Test
    @DisplayName("본사 사용자는 응답의 tenancyCode가 HQ이다")
    void 본사_tenancyCode_HQ() {
        given(userRepository.findByRoleAndStatusOrderByEmployeeNumber(Role.HQ_MANAGER, UserStatus.ACTIVE))
                .willReturn(List.of(hqManager()));

        List<InternalUserResponse> result = internalUserService.getNotificationUsers(
                new InternalUserSearchRequest(Role.HQ_MANAGER, null, null));

        assertThat(result.get(0).tenancyCode()).isEqualTo("HQ");
    }

    @Test
    @DisplayName("조건에 맞는 사용자가 없으면 빈 목록을 반환한다")
    void 빈_결과() {
        given(userRepository.findByRoleAndTenancyCodeAndStatusOrderByEmployeeNumber(
                Role.BRANCH_STAFF, "WH-BR-999", UserStatus.ACTIVE))
                .willReturn(List.of());

        List<InternalUserResponse> result = internalUserService.getNotificationUsers(
                new InternalUserSearchRequest(Role.BRANCH_STAFF, "WH-BR-999", null));

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("사번 목록에 해당하는 사원의 사번과 이름을 응답한다")
    void 이름_조회() {
        given(userRepository.findAllByEmployeeNumberIn(List.of("HQ001", "BR001")))
                .willReturn(List.of(hqManager(), branchManager()));

        List<InternalUserNameResponse> result = internalUserService.getUserNames(List.of("HQ001", "BR001"));

        assertThat(result)
                .extracting(InternalUserNameResponse::employeeNumber, InternalUserNameResponse::name)
                .containsExactlyInAnyOrder(tuple("HQ001", "김영희"), tuple("BR001", "이상철"));
    }

    @Test
    @DisplayName("중복된 사번은 한 번만 조회한다")
    void 이름_조회_중복_제거() {
        given(userRepository.findAllByEmployeeNumberIn(any())).willReturn(List.of(hqManager()));

        internalUserService.getUserNames(List.of("HQ001", "HQ001"));

        verify(userRepository).findAllByEmployeeNumberIn(List.of("HQ001"));
    }

    @Test
    @DisplayName("없는 사번은 에러 없이 응답에서 제외한다")
    void 이름_조회_없는_사번_제외() {
        given(userRepository.findAllByEmployeeNumberIn(List.of("HQ001", "NONE01")))
                .willReturn(List.of(hqManager()));

        List<InternalUserNameResponse> result = internalUserService.getUserNames(List.of("HQ001", "NONE01"));

        assertThat(result).extracting(InternalUserNameResponse::employeeNumber).containsExactly("HQ001");
    }
}