package com.interview.auth.service;

import java.nio.charset.StandardCharsets;

import javax.annotation.PostConstruct;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 시작할 때 비밀키 설정을 검사한다. local 이 아니면(dev · prod) 개발용 기본값으로 뜨지 못하게 막는다.
 * 전에는 prod 에서만 막아, dev 에서 환경변수를 빼먹으면 저장소에 적힌 기본값으로 떴다(2026-11-29 검토).
 * local 프로파일을 dev · prod 와 함께 켜는 것도 막는다: local 은 가짜 데이터 넣기(seed.LocalSeedRunner)와 개발용 로그인을 켜는데,
 * 함께 켜면 DB 는 dev · prod 의 것(Oracle)이라 실제 면접 일정이 옮겨지고 누구나 사번만으로 로그인할 수 있게 된다(2026-11-29 검토).
 */
@Component
@RequiredArgsConstructor
public class SecretsGuard {

    /** local 이 아닐 때 내부 키(X-Internal-Key)의 최소 길이(바이트). */
    static final int INTERNAL_KEY_MIN_BYTES = 16;

    private final AppSecurityProperties props;
    private final Environment env;

    @PostConstruct
    public void check() {
        if (env.acceptsProfiles(Profiles.of("local")) && env.acceptsProfiles(Profiles.of("dev", "prod"))) {
            throw new IllegalStateException("local 프로파일은 dev, prod 와 함께 켤 수 없습니다. local 은 가짜 데이터 넣기와 개발용 로그인을 켭니다. "
                    + "SPRING_PROFILES_ACTIVE 에서 local 을 빼 주세요.");
        }
        requireLength("JWT_SECRET(app.security.jwt-secret)", props.getJwtSecret());
        requireLength("ROOM_TICKET_SECRET(app.security.room-ticket-secret)", props.getRoomTicketSecret());
        if (props.getInternalKey() == null || props.getInternalKey().trim().isEmpty()) {
            throw new IllegalStateException("INTERNAL_API_KEY(app.security.internal-key)가 비어 있습니다.");
        }
        // local(테스트는 local + test)에서만 개발용 기본값과 짧은 내부 키를 받는다. 그 밖의 프로파일(dev, prod, 프로파일 없음)은 모두 거부한다
        if (!env.acceptsProfiles(Profiles.of("local"))) {
            if (AppSecurityProperties.DEV_INTERNAL_KEY.equals(props.getInternalKey())
                    || AppSecurityProperties.DEV_ROOM_TICKET_SECRET.equals(props.getRoomTicketSecret())) {
                throw new IllegalStateException("local 이 아닌 프로파일에서는 INTERNAL_API_KEY, ROOM_TICKET_SECRET 을 개발용 기본값으로 둘 수 없습니다. "
                        + "환경변수를 확인하세요.");
            }
            if (props.getInternalKey().trim().getBytes(StandardCharsets.UTF_8).length < INTERNAL_KEY_MIN_BYTES) {
                throw new IllegalStateException("INTERNAL_API_KEY(app.security.internal-key) 는 " + INTERNAL_KEY_MIN_BYTES
                        + "바이트 이상이어야 합니다. 환경변수를 확인하세요.");
            }
        }
    }

    private void requireLength(String name, String value) {
        if (value == null || value.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(name + " 는 32바이트 이상이어야 합니다(HS256). 환경변수를 확인하세요.");
        }
    }
}
