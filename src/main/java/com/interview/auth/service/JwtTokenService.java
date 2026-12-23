package com.interview.auth.service;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.interview.auth.dto.CurrentUser;
import com.interview.user.dto.UserRole;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;

/** access 토큰(JWT, HS256) 발급과 검증. */
@Service
@RequiredArgsConstructor
public class JwtTokenService {

    private final AppSecurityProperties props;

    /** sub = 사번(2026-12-06. 숫자 사용자 id 는 쓰지 않는다). role: 실제 역할(개인 · 부서 관리자 권한 줄로 본 것). */
    public String createAccessToken(String employeeNo, String name, UserRole role) {
        Date now = new Date();
        return Jwts.builder()
                .setSubject(employeeNo)
                .claim("name", name)
                .claim("role", role.name())
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + props.getAccessTtlSeconds() * 1000L))
                .signWith(key(), SignatureAlgorithm.HS256)
                .compact();
    }

    /** 만료면 ExpiredJwtException, 그 밖의 문제는 JwtException 을 던진다. */
    public CurrentUser parseAccessToken(String token) {
        Claims claims = Jwts.parserBuilder().setSigningKey(key()).build().parseClaimsJws(token).getBody();
        return new CurrentUser(claims.getSubject(), claims.get("name", String.class), UserRole.valueOf(claims.get("role", String.class)));
    }

    private SecretKey key() {
        return Keys.hmacShaKeyFor(props.getJwtSecret().getBytes(StandardCharsets.UTF_8));
    }
}
