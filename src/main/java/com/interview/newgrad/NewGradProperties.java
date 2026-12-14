package com.interview.newgrad;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/** app.new-grad.*: 신입 지원자 파일 · 면접 일정(관리자 > 신입)의 설정. */
@Component
@ConfigurationProperties(prefix = "app.new-grad")
@Getter
@Setter
public class NewGradProperties {

    /**
     * 기본 채용 시즌의 이름(옮기는 동안만). 시즌 없는 경로(`/api/v1/new-grad/…`)와 아직 시즌별 표로 옮기지 않은 것(면접 일정 · 질문 만들기 ·
     * 면접위원 화면)이 이 이름의 시즌을 쓴다. 서버가 뜰 때 없으면 아래 연도 · 반기로 만든다.
     */
    private String defaultSeasonName = "2026년 하반기 신입 채용";

    private int defaultSeasonYear = 2026;

    /** H1(상반기) · H2(하반기). */
    private String defaultSeasonHalf = "H2";

    /** 기본 채용 시즌의 신입 유형(2026-12-14. 시즌마다 유형이 하나다). */
    private String defaultSeasonType = "OPEN";

    /** 채용 시즌의 마감일 = 그 시즌의 마지막 면접일 + 이 날 수. */
    private int closeDays = 3;

    /** 마감일 다음 날 00:00 에 진행 중인 시즌을 저절로 마감한다. false 면 손으로만 마감한다. */
    private boolean autoClose = true;

    /** 열 표의 위치(엑셀의 열 이름 ↔ 행의 키, 블라인드 열). */
    private String columnsLocation = "classpath:newgrad-columns.yml";

    /** 파일 하나에서 읽는 줄 수의 상한. */
    private int maxRows = 20000;

    /**
     * 지원자 파일을 올릴 때마다, 아직 질문을 만든 적이 없는 지원자의 질문과 사전 리포트 만들기를 접수한다.
     * false 면 접수하지 않는다(관리자가 화면의 "다시 만들기"로 만든다). 파일 8개를 하나씩 올리므로 기본은 false 다.
     */
    private boolean generateOnUpload = false;

    /** 조에 넣을 면접위원 · 지원자 찾기의 결과 수. */
    private int searchLimit = 8;

    /** 화면에서 조에 넣은 면접위원의 회사명 칸에 넣을 값(일정 파일에 있던 사람은 파일의 값을 쓴다). */
    private String defaultCompany = "";

    private Seed seed = new Seed();

    private Generation generation = new Generation();

    /** 사전 리포트 · 질문 만들기의 다시 시도(화면에서 고치지 않는 숫자라 표가 아니라 여기에 둔다). */
    @Getter
    @Setter
    public static class Generation {
        /** 한 번 만들기에 시도하는 횟수의 상한(처음 시도 포함). */
        private int maxAttempts = 3;
        /** 오류가 난 뒤 다시 시도할 때까지 기다리는 초. */
        private int retrySeconds = 300;
        /** 만드는 중인 채 이 분을 넘기면 서버가 멈춘 것으로 보고 오류로 친다. */
        private int staleMinutes = 30;
        /**
         * 고른 질문만 다시 만들기(범위 SELECTED)가 만드는 중인 채 이 분을 넘기면 멈춘 것으로 본다(2026-12-10). 고른 질문 ID 가 메모리에만 있어
         * 서버가 다시 뜨면 이어서 만들 수 없으므로 30분을 기다리지 않는다. Agent 호출 두 번(질문 · 예상 꼬리질문)의 제한 시간보다 길게 둔다.
         */
        private int selectedStaleMinutes = 12;
    }


    @Getter
    @Setter
    public static class Seed {
        /** local 에서 지어낸 견본(지원자 파일 8종, 일정 파일 2종)을 넣는다. 이미 올린 파일이 있으면 넣지 않는다. */
        private boolean enabled = false;
        /** 견본 지원자의 질문과 사전 리포트 만들기를 접수한다. */
        private boolean generate = true;
        /** 견본 지원자 수. */
        private int applicants = 30;
    }
}
