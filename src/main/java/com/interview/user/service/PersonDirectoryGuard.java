package com.interview.user.service;

import javax.annotation.PostConstruct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 시작할 때 사내 사람 정보(PersonDirectory)가 지어낸 견본(app.hr.mode=fake)인지 본다(2026-12-06 점검 M5).
 * 2026-12-18 부터 기본은 사내 USERS · DEPARTMENT 표를 읽는 db 다(DbPersonDirectory). 설정이 없어도 db 로 본다.
 * 사람 정보는 누가 로그인하는지 · 누가 관리자인지의 바탕이라, 견본으로 뜨면 실제 직원은 아무도 찾지 못하고 견본 사번만 사람으로 보인다.
 * <ul>
 * <li>prod: 뜨지 않는다. app.hr.mode 를 db 로 둔다.</li>
 * <li>dev: 뜬다. 시작할 때 경고를 남긴다(Agent 도 prod 만 실제 호출을 강제한다).</li>
 * <li>local(테스트 포함): 견본이 정상이다.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class PersonDirectoryGuard {

    private static final Logger log = LoggerFactory.getLogger(PersonDirectoryGuard.class);

    static final String FAKE = "fake";
    static final String DB = "db";

    private final Environment env;

    @PostConstruct
    public void check() {
        String mode = env.getProperty("app.hr.mode", DB).trim();
        if (!FAKE.equalsIgnoreCase(mode) || env.acceptsProfiles(Profiles.of("local"))) {
            return;
        }
        if (env.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("prod 에서는 사내 사람 정보를 지어낸 견본(app.hr.mode=fake)으로 둘 수 없습니다. "
                    + "사내 USERS · DEPARTMENT 표를 읽도록 app.hr.mode 를 db 로 바꿔 주세요.");
        }
        log.warn("사내 사람 정보가 지어낸 견본입니다(app.hr.mode=fake). 실제 직원은 찾지 못하고 견본 사번(resources/people/sample-people.tsv)만 사람으로 보입니다. "
                + "사내 표를 읽으려면 app.hr.mode 를 db 로 둡니다.");
    }
}
