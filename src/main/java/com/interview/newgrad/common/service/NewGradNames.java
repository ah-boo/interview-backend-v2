package com.interview.newgrad.common.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.auth.dto.CurrentUser;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/**
 * 새 DB 구상의 표는 등록 · 수정한 사람을 사번으로 남긴다. 화면에는 사번으로 찾은 이름을 보인다
 * (`docs/db-v2/20261204/new-grad-db.md` 2절 8번. 에이전트 관리와 같은 규칙이다).
 */
@Component
@RequiredArgsConstructor
public class NewGradNames {

    /** 사내 사람 정보에 없는 사번(퇴사 등)의 이름 자리에 보이는 글. */
    public static final String UNKNOWN = "-";

    private final PersonDirectory people;

    /** 요청 하나 동안 쓰는 찾기(같은 사번을 여러 번 읽지 않는다). */
    public Lookup lookup() {
        return new Lookup();
    }

    /** 등록아이디 · 수정아이디에 넣을 값: 로그인한 사람의 사번. */
    public static String who(CurrentUser user) {
        String no = user == null ? null : user.getEmployeeNo();
        return no == null || no.trim().isEmpty() ? AuditedRow.SYSTEM : no.trim();
    }

    public final class Lookup {
        private final Map<String, String> found = new HashMap<String, String>();

        /** 그 사번의 이름. 사번이 없거나 SYSTEM 이면 null(서버가 넣은 줄), 사내 사람 정보에 없는 사번이면 "-". */
        public String of(String employeeNo) {
            if (employeeNo == null || AuditedRow.SYSTEM.equals(employeeNo)) {
                return null;
            }
            String name = found.get(employeeNo);
            if (name == null) {
                String known = people.nameOf(employeeNo);
                name = known == null ? UNKNOWN : known;
                found.put(employeeNo, name);
            }
            return name;
        }
    }
}
