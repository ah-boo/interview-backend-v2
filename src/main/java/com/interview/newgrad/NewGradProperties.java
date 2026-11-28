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

    /** 올린 지원자를 넣을 채용(IV_RECRUITMENT)의 id. 비워 두면 recruitmentTitle 로 찾고, 없으면 그 이름으로 만든다. */
    private Long recruitmentId;

    /** recruitmentId 가 없을 때 찾거나 만드는 신입 채용의 이름. */
    private String recruitmentTitle = "신입 지원자(파일 등록)";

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
