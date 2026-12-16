package org.allright.serveruser.user.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

import java.time.OffsetDateTime;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@DynamicUpdate
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length=10)
    private String employeeNumber;

    @Column(nullable = false, length = 10)
    private String name;

    @Column(nullable = false, unique = true, length = 50)
    private String email;

    @Column(nullable = false)
    private String password;

    private OffsetDateTime passwordChangedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private TenancyType tenancyType;

    @Column(nullable = false, length = 30)
    private String tenancyCode;

    @Column(nullable = false, length = 50)
    private String tenancyName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private Role role;

    @Column(length = 20)
    private String position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private WorkContext workContext;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private UserStatus status = UserStatus.PENDING;

    private OffsetDateTime lastLoginAt;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    @Builder
    private User(
            String employeeNumber, String name, String email, String encodedPassword,
            TenancyType tenancyType, String tenancyCode, String tenancyName,
            Role role, String position, WorkContext workContext, UserStatus status,
            OffsetDateTime createdAt
    ) {
        this.employeeNumber = employeeNumber;
        this.name = name;
        this.email = email;
        this.password = encodedPassword;
        this.tenancyType = tenancyType;
        this.tenancyCode = tenancyCode;
        this.tenancyName = tenancyName;
        this.role = role;
        this.position = position;
        this.workContext = workContext;
        this.status = (status != null) ? status : UserStatus.PENDING;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public void updateLastLogin(OffsetDateTime at) {
        this.lastLoginAt = at;
    }

    public boolean isPasswordChangeRequired() {
        return status == UserStatus.PENDING;
    }

    // 사용자 본인이 변경
    public void changePassword(String encodedPassword, OffsetDateTime at) {
        this.password = encodedPassword;
        this.passwordChangedAt = at;

        if (this.status == UserStatus.PENDING) {
            this.status = UserStatus.ACTIVE;
        }

        this.updatedAt = at;
    }

    // 관리자가 변경
    public void resetPassword(String encodedTemporaryPassword, OffsetDateTime at) {
        this.password = encodedTemporaryPassword;
        this.status = UserStatus.PENDING;
        this.passwordChangedAt = null;
        this.updatedAt = at;
    }

    public void update(String name, String email, Role role, String position, String tenancyCode,
                       String tenancyName, WorkContext workContext, OffsetDateTime at) {
        this.name = name;
        this.email = email;
        this.role = role;
        this.tenancyType = role.getTenancyType();
        this.tenancyCode = tenancyCode;
        this.tenancyName = tenancyName;
        this.position = position;
        this.workContext = workContext;
        this.updatedAt = at;
    }

    public void suspend(OffsetDateTime at) {
        this.status = UserStatus.SUSPENDED;
        this.updatedAt = at;
    }

    // 비밀번호 변경을 하지 않았는데 PENDING 상태에서 ACTIVE로 변경하는 경우를 대비한다.
    public void activate(OffsetDateTime at) {
        this.status = (passwordChangedAt == null) ? UserStatus.PENDING : UserStatus.ACTIVE;
        this.updatedAt = at;
    }

    public boolean isSuspended() {
        return this.status == UserStatus.SUSPENDED;
    }
}