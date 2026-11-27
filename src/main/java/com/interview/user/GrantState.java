package com.interview.user;

/** 면접위원 권한의 상태. ACTIVE 사용 중, SOON 곧 만료, REVOKED 회수됨(만료일이 지남), NONE 맡은 면접 없음. */
public enum GrantState {
    ACTIVE, SOON, REVOKED, NONE
}
