package com.interview.briefing;

/**
 * 저녁 자동 생성({@link BriefingNightBatch})에 "아직 만들지 않은 질문 · 사전 리포트"를 대는 곳. 지금은 신입만 구현한다(경력은 가져온 뒤 스스로 줄을 세운다).
 * briefing 은 신입 · 경력의 저장 방식을 알지 않는다. 신입은 사전 리포트 작업(AI 작업 표)을 거치지 않고 자기 표로 만들므로,
 * 동시에 도는 수 · 실패 · 시간대 건수를 여기로 알려 준다.
 */
public interface NightBatchSource {

    /**
     * 아직 만든 적이 없는(또는 다시 만들) 지원자를 요청 줄(ITV_GEN_REQ)에 세운다(2026-12-29. 앞에는 면접일이 가장 가까운 하나를 바로 접수했다).
     * startAt: 줄이 돌기 시작할 때. 이미 기다리는 줄이 있는 지원자는 넣지 않는다. 돌려주는 값은 넣은 줄 수.
     */
    int feed(java.time.LocalDateTime startAt);

    /** 아직 만든 적이 없어 저녁 자동 생성이 만들 것의 수(지원자 × 면접 종류). 시스템 상태 화면이 "남은 것"으로 보여 준다. */
    int pendingCount();

    /**
     * 사전 리포트 작업(AI 작업 표)을 거치지 않고 스스로 만드는 곳(신입)이 지금 만들고 있는 수. 동시에 도는 수에 더한다. 그런 것이 없으면 0.
     */
    default long activeCount() {
        return 0L;
    }

    /** 스스로 만드는 곳에서 가장 최근에 끝난 것이 실패였으면 그때, 아니면 null(실패 뒤에 잠깐 쉴지 볼 때). */
    default java.time.LocalDateTime lastFinishedIfFailed() {
        return null;
    }

    /** 스스로 만드는 곳이 그 동안에 접수한 수: { 만든 것, 실패한 것, 만드는 중 }. */
    default long[] countsCreatedBetween(java.time.LocalDateTime from, java.time.LocalDateTime to) {
        return new long[3];
    }

    /** 스스로 만드는 곳이 그 동안에 접수한 것 가운데 마지막으로 만들어진 때. 없으면 null. */
    default java.time.LocalDateTime lastSucceededCreatedBetween(java.time.LocalDateTime from, java.time.LocalDateTime to) {
        return null;
    }
}
