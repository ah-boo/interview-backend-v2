package com.interview.experienced.sync.service;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.experienced.sync.entity.ExpImport;
import com.interview.experienced.sync.repository.ExpImportRepository;

import lombok.RequiredArgsConstructor;

/**
 * 경력 불러오기 기록(`ITV_EXP_APLCNT_IMP`)의 시작과 실패 남기기.
 * 불러오기 본문은 한 트랜잭션이라 실패하면 모두 되돌아간다. 기록은 그와 따로 남아야 하므로 여기서는 자기 트랜잭션을 연다.
 * - 한 번에 하나만 돈다: 불러오는 중인 줄이 있으면 409 IMPORT_RUNNING.
 *   (설계의 함수 유니크 인덱스는 JPA 와 H2 로 적을 수 없어 서버 검사만 있다. 서버 한 대 안에서는 {@link ExperiencedSyncService} 가 차례로 들어오게 한다.)
 * - 불러오던 서버가 멈춰 "불러오는 중"으로 남은 줄은 {@link #STALE_MINUTES}분이 지나면 실패로 돌리고 새로 시작한다.
 *   이 서버가 지금 돌리고 있는 줄은 시간이 지나도 멈춘 것으로 보지 않는다(2026-12-22. 오래 걸리는 불러오기 중에 단추를 누르면 둘이 같이 돌았다).
 *   다른 서버가 돌리는 줄은 살아 있는지 알 수 없어 시간으로만 본다.
 */
@Component
@RequiredArgsConstructor
public class ExpImports {

    /** 이 시간(분)보다 오래 "불러오는 중"인 줄은 멈춘 것으로 본다. */
    public static final int STALE_MINUTES = 30;

    private final ExpImportRepository importRepository;
    /** 이 서버가 지금 돌리고 있는 불러오기 기록의 ID(시작할 때 넣고 {@link #finished} 가 뺀다). */
    private final Set<String> working = ConcurrentHashMap.newKeySet();

    /** 지금 정말 불러오는 중인가. 불러오던 서버가 멈춰 "불러오는 중"으로 남은 줄이면 false(다시 불러올 수 있다). */
    public boolean isRunning(ExpImport i, LocalDateTime now) {
        return ExpImport.RUNNING.equals(i.getStatus())
                && (working.contains(i.getId()) || i.getCreatedAt().isAfter(now.minusMinutes(STALE_MINUTES)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ExpImport begin(String who, String kind) {
        LocalDateTime now = Times.now();
        for (ExpImport running : importRepository.findByStatus(ExpImport.RUNNING)) {
            if (isRunning(running, now)) {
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
        i = importRepository.saveAndFlush(i);
        working.add(i.getId());
        return i;
    }

    /** 그 불러오기가 끝났다(성공이든 실패든). 부르는 쪽이 finally 에서 부른다. */
    public void finished(String importId) {
        working.remove(importId);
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
