package com.interview.auth.service;

/**
 * refresh 토큰 저장소. 교체 지점: app.token-store.type = memory | redis
 * - memory: {@link InMemoryTokenStore} (local, 서버 한 대)
 * - redis : {@link RedisTokenStore} (dev/prod, Sentinel)
 */
public interface TokenStore {

    /** employeeNo: 그 토큰의 사람(사번. 2026-12-06 숫자 사용자 id 에서 바꿈). */
    void save(String refreshToken, String employeeNo, long ttlSeconds);

    /** 없거나 만료면 null. */
    String findEmployeeNo(String refreshToken);

    void remove(String refreshToken);
}
