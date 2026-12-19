package com.interview.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 뜰 때 권한 두 줄(ADMIN · INTERVIEWER)과 처음 관리자(app.permission.initial-admins)를 넣는다(모든 프로파일. system-db.md 2절 8번).
 * 끝난 권한 줄(end_at ≤ 지금)은 app.permission.expire-poll-millis 마다 지운다(2절 4번의 "매일 0시"를 짧은 간격으로 본다).
 * 서버 여러 대가 동시에 넣으려 하면 권한 두 줄은 기본 키에 걸린 쪽이 넘어간다. 처음 관리자 줄은 유니크가 없어(2026-12-17) 겹쳐 들어갈 수 있다. 처음에는 한 대만 먼저 띄운다(`docs/setup.md`).
 */
@Component
@Order(8)
@RequiredArgsConstructor
public class PermissionInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PermissionInitializer.class);

    private final PermissionService permissionService;
    private final PersonDirectory people;
    private final PermissionProperties props;

    @Override
    public void run(ApplicationArguments args) {
        try {
            permissionService.ensurePermissions();
        } catch (DataIntegrityViolationException e) {
            log.info("권한 두 줄은 다른 서버가 이미 넣었습니다(기본 키가 겹쳤다).");
        }
        for (String raw : props.getInitialAdmins()) {
            // 처음 관리자는 녹스아이디로 적는다(2026-12-18). 사내 USERS 에서 찾아 그 값으로 넣는다(2026-12-19 사용자 규칙: 계정은 USERS 에서
            // 찾은 녹스아이디만 넣는다). 재직 · 휴직자 가운데 없으면 넣지 않고 알린다(서버는 뜬다)
            String typed = raw == null ? "" : raw.trim();
            if (typed.isEmpty()) {
                continue;
            }
            PersonDirectory.Person person = people.find(typed).orElse(null);
            if (person == null) {
                log.warn("처음 관리자 설정(app.permission.initial-admins)의 Knox ID 를 사내 인사 정보에서 찾지 못해 넣지 않았습니다: {}", typed);
                continue;
            }
            String no = person.getEmployeeNo();
            // 유니크가 없어(2026-12-17) 겹침은 예외로 오지 않는다. 있는지 보고 넣는다(빈 DB 에는 서버 한 대만 먼저 띄운다. docs/setup.md 5장)
            if (permissionService.ensureInitialAdmin(no)) {
                log.info("처음 관리자 권한을 넣었습니다 Knox ID={}", no);
            }
        }
    }

    @Scheduled(initialDelayString = "${app.permission.expire-poll-millis:600000}", fixedDelayString = "${app.permission.expire-poll-millis:600000}")
    public void expire() {
        if (!props.isExpireEnabled()) {
            return;
        }
        int n = permissionService.deleteExpired();
        if (n > 0) {
            log.info("끝난 권한 줄 {}개를 지웠습니다.", Integer.valueOf(n));
        }
    }
}
