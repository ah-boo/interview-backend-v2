package com.interview.user;

import java.util.Optional;

/**
 * 사번으로 그 사람의 메일 주소를 찾는 곳의 교체 지점(2026-12-06). 사내에서는 사내 사용자 표(USERS)의 메일 주소를 읽는다.
 * 그 구현은 사내에서 새 클래스 + 설정값으로 붙인다(이 레포에는 사내 표가 없다). 지금은 fake({@link FakeMailAddressDirectory}) 하나다.
 * 경력 리포트 메일(experienced.ExpMailWork)이 보낼 때마다 불러 그때의 주소로 보내고 발송 줄에 남긴다(새 DB 구상 experienced-db.md 3.26).
 */
public interface MailAddressDirectory {

    /** 사번은 받은 그대로 넘어온다. 주소가 없으면 빈 값. */
    Optional<String> emailOf(String employeeNo);
}
