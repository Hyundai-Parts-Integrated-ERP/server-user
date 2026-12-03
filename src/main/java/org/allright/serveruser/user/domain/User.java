package org.allright.serveruser.user.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length=10)
    private String employeeNumber;

    @Column(nullable = false, length = 10)
    private String name;

    @Column(unique = true, length = 50)
    private String email;

    @Column(nullable = false)
    private String password;

    private LocalDateTime passwordChangedAt;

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
    @Column(length = 10)
    private WorkContext workContext;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private UserStatus status = UserStatus.PENDING;

    private LocalDateTime lastLoginAt;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    @Builder
    private User(
            String employeeNumber, String name, String email, String encodedPassword,
            TenancyType tenancyType, String tenancyCode, String tenancyName,
            Role role, String position, WorkContext workContext, UserStatus status,
            LocalDateTime createdAt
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
    }

    public void updateLastLogin() {
        this.lastLoginAt = LocalDateTime.now();
    }

    public boolean isPasswordChangeRequired() {
        return status == UserStatus.PENDING;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
        this.passwordChangedAt = LocalDateTime.now();

        if (this.status == UserStatus.PENDING) {
            this.status = UserStatus.ACTIVE;
        }
    }

    public void resetPassword(String encodedTemporaryPassword) {
        this.password = encodedTemporaryPassword;
        this.status = UserStatus.PENDING;
    }
}