package org.allright.serveruser.user.seed;

import com.opencsv.CSVReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.user.domain.*;
import org.allright.serveruser.user.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.user.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStreamReader;
import java.io.Reader;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;

@Slf4j
@Component
@RequiredArgsConstructor
public class UserSeedRunner implements CommandLineRunner {

    // users.csv 시드 사용자가 쓰는 지점 warehouse만 매핑
    // 정확한 이름은 warehouses.csv 에서 확인
    private static final Map<String, String> BRANCH_NAMES = Map.of(
            "WH-BR-001", "서울 강남지점",
            "WH-BR-038", "부산 광안리지점",
            "WH-BR-053", "광주 상무지점"
    );

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ResourceLoader resourceLoader;

    private final Clock clock;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (userRepository.count() > 0) return;

        Resource csv = resourceLoader.getResource("classpath:seed/master/users.csv");
        try (Reader reader = new InputStreamReader(csv.getInputStream(), UTF_8);
                CSVReader csvReader = new CSVReader(reader)) {

            List<String[]> rows = csvReader.readAll();
            for (int i = 1; i < rows.size(); i++) {     // i = 1 부터 시작 -> 헤더 행을 건너 뛴다.
                String[] row = rows.get(i);

                String employeeNumber = row[0];
                String name = row[1];
                String position = row[2].isBlank() ? null : row[2];
                Role role = Role.valueOf(row[3]);
                TenancyType type = TenancyType.valueOf(row[4]);
                String code = row[5];
                UserStatus status = UserStatus.valueOf(row[6]);
                OffsetDateTime createdAt = LocalDate.parse(row[7])
                        .atStartOfDay(clock.getZone())
                        .toOffsetDateTime();

                // 시드 사용자 이메일. CSV에 컬럼이 없어 사번으로 만든다 (예: hq001@hyundaiparts.com)
                String email = employeeNumber.toLowerCase() + "@hyundaiparts.com";

                // 시드 사용자의 근무 환경. CSV에 컬럼이 없어 여기서 정한다. 정비사(현장)만 MOBILE
                WorkContext workContext = "정비사".equals(position) ? WorkContext.MOBILE : WorkContext.DESK;

                String tenancyName = type == TenancyType.HQ ? "HQ" : BRANCH_NAMES.get(code);
                if (tenancyName == null) {
                    throw new BusinessException(UserErrorCode.BRANCH_NAME_NOT_FOUND);
                }

                // 같은 비밀번호여도 salt가 다르므로 사용자마자 따로 해싱
                String encoded = passwordEncoder.encode("pass1234");

                userRepository.save(User.builder()
                        .employeeNumber(employeeNumber)
                        .name(name)
                        .encodedPassword(encoded)
                        .email(email)
                        .tenancyType(type)
                        .tenancyCode(code)
                        .tenancyName(tenancyName)
                        .role(role)
                        .position(position)
                        .workContext(workContext)
                        .status(status)
                        .createdAt(createdAt)
                        .build()
                );

                log.info("마스터 사용자 시드 등록 employeeNumber={} role={}", employeeNumber, role);
            }
        }
    }
}
