package com.interview.auth.service;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 메모리 저장소. 서버를 다시 띄우면 refresh 토큰이 사라진다(local 용). */
@Component
@ConditionalOnProperty(name = "app.token-store.type", havingValue = "memory", matchIfMissing = true)
public class InMemoryTokenStore implements TokenStore {

    private final Map<String, Entry> tokens = new ConcurrentHashMap<String, Entry>();

    private static final class Entry {
        final String employeeNo;
        final long expiresAt;

        Entry(String employeeNo, long expiresAt) {
            this.employeeNo = employeeNo;
            this.expiresAt = expiresAt;
        }
    }

    @Override
    public void save(String refreshToken, String employeeNo, long ttlSeconds) {
        purgeExpired();
        tokens.put(refreshToken, new Entry(employeeNo, System.currentTimeMillis() + ttlSeconds * 1000L));
    }

    @Override
    public String findEmployeeNo(String refreshToken) {
        if (refreshToken == null) {
            return null;
        }
        Entry entry = tokens.get(refreshToken);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt < System.currentTimeMillis()) {
            tokens.remove(refreshToken);
            return null;
        }
        return entry.employeeNo;
    }

    @Override
    public void remove(String refreshToken) {
        if (refreshToken != null) {
            tokens.remove(refreshToken);
        }
    }

    private void purgeExpired() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Entry>> it = tokens.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expiresAt < now) {
                it.remove();
            }
        }
    }
}
