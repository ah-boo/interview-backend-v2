package com.interview.experienced;

import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 경력 불러오기 기록(`ITV_EXP_APLCNT_IMP`)의 시작과 실패 남기기.
 * 불러오기 본문은 한 트랜잭션이라 실패하면 모두 되돌아간다. 기록은 그와 따로 남아야 하므로 여기서는 자기 트랜잭션을 연다.
 * - 한 번에 하나만 돈다: 불러오는 중인 줄이 있으면 409 IMPORT_RUNNING.
 *   (설계의 함수 유니크 인덱스는 JPA 와 H2 로 적을 수 없어 서버 검사만 있다. 서버 한 대 안에서는 {@link ExperiencedSyncService} 가 차례로 들어오게 한다.)
 * - 불러오던 서버가 멈춰 "불러오는 중"으로 남은 줄은 {@link #STALE_MINUTES}분이 지나면 실패로 돌리고 새로 시작한다.
 */
@Component
@RequiredArgsConstructor
class ExpImports {

    /** 이 시간(분)보다 오래 "불러오는 중"인 줄은 멈춘 것으로 본다. */
    static final int STALE_MINUTES = 30;

    private final ExpImportRepository importRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ExpImport begin(String who, String kind) {
        LocalDateTime now = Times.now();
        for (ExpImport running : importRepository.findByStatus(ExpImport.RUNNING)) {
            if (running.getCreatedAt().isAfter(now.minusMinutes(STALE_MINUTES))) {
                throw new ApiException(HttpStatus.CONFLICT, "IMPORT_RUNNING", "지원자 정보를 불러오는 중입니다. 끝난 뒤에 다시 해 주세요.");
            }
            running.setStatus(ExpImport.FAILED);
            running.setFailureReason("불러오던 서버가 멈춘 것으로 보고 실패로 돌렸습니다.");
            running.setFinishedAt(now);
            running.touch(who, now);
            importRepository.save(running);
        }
        ExpImport i = new ExpImport();
        i.setKind(kind);
        i.setStatus(ExpImport.RUNNING);
        i.stamp(who, now);
        return importRepository.saveAndFlush(i);
    }

    /** 실패로 끝낸다. 수는 비워 둔다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(String importId, String who, String reason) {
        ExpImport i = importRepository.findById(importId).orElse(null);
        if (i == null || !ExpImport.RUNNING.equals(i.getStatus())) {
            return;
        }
        LocalDateTime now = Times.now();
        i.setStatus(ExpImport.FAILED);
        i.setFailureReason(reason == null || reason.length() <= 1000 ? reason : reason.substring(0, 1000));
        i.setFinishedAt(now);
        i.touch(who, now);
        importRepository.save(i);
    }
}
