package com.interview.briefing;

import java.time.LocalDateTime;

/** 요청 줄을 실제로 돌리는 곳(신입 · 경력이 하나씩 댄다). 차례는 {@link GenRequestDispatcher} 가 정한다. */
public interface GenRequestHandler {

    /** 맡는 구분({@link GenRequest#NEW_GRAD} · {@link GenRequest#EXPERIENCED}). */
    String track();

    /** 이 서버가 지금 이 줄을 돌릴 수 있는가(고른 질문만 다시 만들기는 고른 질문을 가진 서버만 돌린다). */
    boolean canRun(GenRequest request);

    /**
     * 줄 하나를 돌린다(부른 스레드에서. 끝날 때까지 돌아오지 않는다). 돌려주는 값은 돌린 뒤의 모습이다:
     * 조각 줄은 결과 줄의 상태, 지원자 줄은 펼쳤는가(만들 것이 없었으면 건너뜀).
     */
    Outcome run(GenRequest request);

    /** 때가 된 지원자 줄(둘 이상. 같은 구분 · 같은 급) 가운데 먼저 시작할 줄. 기본은 앞에 온 줄이다. 신입은 면접일이 가까운 지원자다. */
    default GenRequest prefer(java.util.List<GenRequest> due) {
        return due.get(0);
    }

    /** 결과 줄의 모습을 요청 줄의 상태로 옮긴 것. */
    final class Outcome {
        /** {@link GenRequest#SUCCEEDED} · {@link GenRequest#RETRY} · {@link GenRequest#FAILED} · {@link GenRequest#SKIPPED}(할 것이 없었다). */
        public final String status;
        public final String reason;
        public final LocalDateTime retryAt;

        private Outcome(String status, String reason, LocalDateTime retryAt) {
            this.status = status;
            this.reason = reason;
            this.retryAt = retryAt;
        }

        public static Outcome done() {
            return new Outcome(GenRequest.SUCCEEDED, null, null);
        }

        /** 결과 줄이 없거나, 앞의 것(사전 리포트)을 아직 기다린다: 그쪽이 끝날 때 새 줄이 생긴다. */
        public static Outcome skipped() {
            return new Outcome(GenRequest.SKIPPED, null, null);
        }

        public static Outcome retry(String reason, LocalDateTime retryAt) {
            return new Outcome(GenRequest.RETRY, reason, retryAt);
        }

        public static Outcome failed(String reason) {
            return new Outcome(GenRequest.FAILED, reason, null);
        }
    }
}
