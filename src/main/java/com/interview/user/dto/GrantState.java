package com.interview.user.dto;

/**
 * 면접위원 권한의 상태. ACTIVE 사용 중, SOON 곧 만료, NONE 지금 쓸 수 있는 면접위원 권한 줄이 없음(받은 적이 없거나 기한이 지나 지웠다).
 * 회수됨(REVOKED)은 2026-12-06 에 없앴다: 기한이 지난 권한 줄은 지우므로 남지 않는다(새 DB 구상 system-db.md 2절 4번 · 5번).
 */
public enum GrantState {
    ACTIVE, SOON, NONE
}
