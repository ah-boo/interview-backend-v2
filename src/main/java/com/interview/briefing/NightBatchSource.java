package com.interview.briefing;

/**
 * 저녁 자동 생성({@link BriefingNightBatch})에 "아직 만들지 않은 질문 · 사전 리포트"를 대는 곳. 신입과 경력이 하나씩 구현한다.
 * briefing 은 신입 · 경력의 저장 방식을 알지 않는다. 신입은 사전 리포트 작업(AI 작업 표)을 거치지 않고 자기 표로 만들므로,
 * 동시에 도는 수 · 실패 · 시간대 건수를 여기로 알려 준다.
 */
public interface NightBatchSource {

    /**
     * 아직 만든 적이 없는 것 가운데 면접일이 가장 가까운 것의 면접일(YYYY-MM-DD).
     * 면접일이 없는 것만 남았으면 빈 글자, 만들 것이 없으면 null.
     * 면접일이 오늘이거나 지난 것, 만들었다가 실패한 것은 세지 않는다.
     */
    String nearestPending();

    /** 위에서 본 것 하나의 만들기를 접수한다. 접수했으면 true. */
    boolean submitNearest();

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
