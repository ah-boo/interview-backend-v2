package com.interview.experienced;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/** app.experienced.*: 경력 지원자 정보 가져오기 · 첨부파일 추출 · 면접 일정(관리자 > 경력)의 설정. */
@Component
@ConfigurationProperties(prefix = "app.experienced")
@Getter
@Setter
public class ExperiencedProperties {

    /** 지원자 정보와 면접 일정을 가져오는 곳: fake(지어낸 견본). 고객 채용 시스템 연동은 아직 없다. */
    private String source = "fake";

    /** 첨부파일에서 글자를 뽑는 곳: fake(견본의 글을 그대로 준다). 실제 추출기는 아직 없다. */
    private String extractor = "fake";

    /** 가져온 지원자를 넣을 채용(IV_RECRUITMENT)의 id. 비워 두면 recruitmentTitle 로 찾고, 없으면 그 이름으로 만든다. */
    private Long recruitmentId;

    /** recruitmentId 가 없을 때 찾거나 만드는 경력 채용의 이름. */
    private String recruitmentTitle = "경력 지원자(채용 시스템 연동)";

    /** 가져올 때 저장하지 않고 버리는 블라인드 칸(종류와 상관없이 칸 이름으로 본다). */
    private List<String> blindColumns = new ArrayList<String>(Arrays.asList("gender", "nationality", "military_status", "military_period"));

    /** 가져올 때, 아직 질문을 만든 적이 없는 지원자의 질문과 사전 리포트 만들기를 접수한다(면접일이 오늘이거나 지난 것은 빼고). */
    private boolean generateOnSync = true;

    /** 뽑힌 글자(빈칸 빼고)가 이보다 적으면 "글자 적음"으로 본다. */
    private int lowChars = 50;

    /** 첨부파일 추출을 요청 스레드 밖에서 돌린다. false 면 그 자리에서 돌린다(테스트). */
    private boolean extractAsync = true;

    /** 추출을 돌리는 스레드 수. */
    private int extractThreads = 2;

    /**
     * 추출 중(RUNNING)으로 이 시간(분)보다 오래 남은 첨부파일은 추출하던 서버가 멈춘 것으로 보고 실패로 돌린다.
     * 추출 한 건이 걸리는 시간보다 넉넉히 길어야 한다(다른 서버가 추출하고 있는 것을 실패로 돌리지 않게).
     */
    private int extractStuckMinutes = 30;

    /** 면접 방에서 질문 하나에 실시간 꼬리 질문을 자동으로 추천하는 횟수(화면에 내려 주는 값. 문서에 정해진 값이 없어 설정으로 둔다). */
    private int followUpMax = 2;

    private Fake fake = new Fake();

    private Seed seed = new Seed();

    @Getter
    @Setter
    public static class Fake {
        /** 견본 지원자 수. */
        private int applicants = 24;
        /** 사용자 시드의 면접위원(E1002 · E1003 · E1004)을 견본 직무 면접에 넣는다. local 에서 면접위원으로 로그인해 볼 때 쓴다. */
        private boolean demoInterviewers = true;
    }

    @Getter
    @Setter
    public static class Seed {
        /** local 에서 띄울 때 한 번 가져온 상태로 만든다(가져온 적이 없을 때만). */
        private boolean enabled = false;
    }
}
