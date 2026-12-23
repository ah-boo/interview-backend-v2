package com.interview.user.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** app.permission.* 설정: 처음 관리자와 끝난 권한 줄 지우기(새 DB 구상 system-db.md 2절 4번 · 8번). */
@ConfigurationProperties(prefix = "app.permission")
@Getter
@Setter
public class PermissionProperties {

    /**
     * 처음 관리자의 사번. 서버가 뜰 때 이 사번에 개인 관리자 권한 줄이 없으면 넣는다(받은 곳 MANUAL, 기한 없음, 등록아이디 SYSTEM).
     * 그 사람의 권한을 화면에서 뺀 뒤에도 다시 뜨면 또 넣으므로, 관리자가 생긴 뒤에는 비워 두는 것이 좋다.
     */
    private List<String> initialAdmins = new ArrayList<String>();

    /** 끝난 권한 줄(end_at ≤ 지금)을 지우는 작업이 보는 간격. 읽을 때는 이미 끝난 줄을 세지 않으므로 늦어도 결과는 같다. */
    private long expirePollMillis = 600000L;

    /** 끝난 권한 줄 지우기를 돌리는가. */
    private boolean expireEnabled = true;
}
