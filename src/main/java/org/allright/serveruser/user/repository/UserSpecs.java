package org.allright.serveruser.user.repository;

import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.dto.request.AdminUserSearchRequest;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public final class UserSpecs {

    private UserSpecs() {}

    // Specification: JPA의 WHERE 조건 하나를 객체로 표현한 것.
    // 검색 조건을 포함한 페이지네이션을 표현할 때 사용한다.
    //      root: 조회 대상 엔티티. 여기서는 User이다
    //      query: 정렬이나 distinct등. 여기서는 사용하지 않는다.
    //      db (CriteriaBuilder): =, LIKE, OR, LOWER() 같은 조건식을 만드는 도구
    //      .allOf(): 각 조건을 AND로 연결
    public static Specification<User> search(AdminUserSearchRequest request) {
        List<Specification<User>> specs = Stream.of(
                keyword(request.keyword()),
                eq("role", request.role()),
                eq("tenancyType", request.tenancyType()),
                eq("tenancyCode", request.tenancyCode()),
                eq("status", request.status())
        )
                .filter(Objects::nonNull)       // null인 조건은 제외한다.
                .toList();

        return Specification.allOf(specs);
    }

    // 사번 또는 이름 일치 검색.
    // SQL로 치면 employee_number LIKE '%hq%' OR name LIKE '%hq%' 이다.
    private static Specification<User> keyword(String keyword) {
        // null이면 조건에서 빠진다.
        if (keyword == null || keyword.isBlank()) return null;

        // 검색어 자체로 "%"나 "_" 등이 들어올 경우 이스케이프 문자로 인식될 수 있으므로 이를 방지
        // "\"를 이스케이프 문자로 지정
        String escaped = keyword.trim().toLowerCase()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");

        String like = "%" + escaped + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("employeeNumber")), like, '\\'),
                cb.like(cb.lower(root.get("name")), like, '\\')
        );

    }

    // 정확히 일치하는 조건을 공통으로 만든다.
    // eq("role", request.role())는 SQL로 치면 role = 'ADMIN' 이다.
    private static Specification<User> eq(String field, Object value) {
        if (value == null || (value instanceof String s && s.isBlank())) {
            return null;
        }

        return (root, query, cb) -> cb.equal(
                root.get(field), value);
    }
}
