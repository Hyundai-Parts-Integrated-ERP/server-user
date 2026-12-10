package org.allright.serveruser.user.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.allright.serveruser.auth.domain.ClientType;

import java.time.OffsetDateTime;

@Entity
@Table(name = "login_histories")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoginHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String employeeNumber;

    @Column(nullable = false, length = 30)
    private String tenancyCode;

    @Column(nullable = false, length = 50)
    private String tenancyName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ClientType clientType;

    @Column(length = 500)
    private String userAgent;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime loggedInAt;

    @Builder
    private LoginHistory(String employeeNumber, String tenancyCode, String tenancyName,
                         ClientType clientType, String userAgent, OffsetDateTime loggedInAt) {
        this.employeeNumber = employeeNumber;
        this.tenancyCode = tenancyCode;
        this.tenancyName = tenancyName;
        this.clientType = clientType;
        this.userAgent = userAgent;
        this.loggedInAt = loggedInAt;
    }

    public static LoginHistory of(User user, ClientType clientType, String userAgent,
                                  OffsetDateTime loggedInAt) {
        return LoginHistory.builder()
                .employeeNumber(user.getEmployeeNumber())
                .tenancyCode(user.getTenancyCode())
                .tenancyName(user.getTenancyName())
                .clientType(clientType)
                .userAgent(normalize(userAgent))
                .loggedInAt(loggedInAt)
                .build();
    }

    private static String normalize(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) return null;
        return userAgent.length() > 500 ? userAgent.substring(0, 500) : userAgent;
    }
}
