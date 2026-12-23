package com.interview.experienced.common.service;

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

    /** 첨부파일의 원본을 두는 파일 저장소: local(서버의 폴더 하나. attachmentDir). 저장소의 종류는 개발 환경에서 정한다. */
    private String attachmentStore = "local";

    /** attachmentStore 가 local 일 때 원본을 두는 폴더. 서버가 두 대면 같은 폴더(공유 저장소)를 보아야 한다. */
    private String attachmentDir = "./data/experienced-attachments";

    /** 가져올 때 저장하지 않고 버리는 블라인드 칸(종류와 상관없이 칸 이름으로 본다). 병역은 2026-12-15 에 뺐다(저장만 한다). */
    private List<String> blindColumns = new ArrayList<String>(Arrays.asList("gender", "nationality"));

    /**
     * 사전 리포트와 기본 질문을 스스로 만든다: 첨부파일이 모두 끝나면 사전 리포트를, 면접 종류마다의 질문을(면접 일정이 없어도 만든다. 2026-12-17. 면접일이 지난 것은 빼고),
     * 다시 추출이 끝나면 둘 다 다시. false 면 화면의 "다시 만들기"로만 만든다.
     */
    private boolean generateOnSync = true;

    /**
     * HR면접(PERSONALITY)의 면접 종류별 리포트 · 질문을 그 지원자의 기술면접(JOB)이 끝난 뒤에, 기술면접의 AI 리포트를 Agent 요청에 실어 만든다
     * (2026-12-21 사용자 결정. API 명세 11.3 · 4.1 previousInterviews). false 면 지금까지와 같이 한꺼번에 만들고 앞 면접의 결과도 싣지 않는다.
     */
    private boolean hrAfterJob = true;

    /** 정해진 때(app.experienced.auto-sync-cron. 매일 19:30)에 지원자 정보를 스스로 가져온다(2026-12-17). false 면 화면의 단추로만 가져온다. */
    private boolean autoSync = true;

    /** 스스로 가져오는 때(cron. 업무 시간대). 서버가 뜬 직후 놓친 차례가 있는지 볼 때도 쓴다. */
    private String autoSyncCron = "0 30 19 * * *";

    /**
     * 지원자 정보를 불러올 때 채용 시스템에서 읽는 범위(일): 기준일(수정일이 있으면 수정일, 없으면 등록일)이 이 날 수 안인 지원자를 모두 읽어
     * 우리 쪽과 내용을 비교한다(2026-12-17 사용자 결정: 7일). 마지막 성공이 이보다 오래됐으면 그 성공 때부터 읽는다(ExperiencedSyncService).
     */
    private int syncWindowDays = 7;

    /** 처음 불러올 때(성공한 지원자 정보 받기가 없다) 읽는 범위(일. 2026-12-17 사용자 결정: 1년). */
    private int initialWindowDays = 365;

    /**
     * 면접 일정을 읽는 범위의 시작: 받는 날에서 이 날 수만큼 앞의 면접일부터 읽는다. 기본 0 = 받는 날(오늘)부터(2026-12-17 사용자 결정).
     * 처음 들여올 때 지난 일정까지 받으려면 늘린다. local 견본(ExperiencedSeed)은 이 값과 상관없이 지난 일정까지 모두 받는다.
     */
    private int schedulePastDays = 0;

    /** 뽑힌 글자(빈칸 빼고)가 이보다 적으면 "글자 적음"으로 본다. */
    private int lowChars = 50;

    /** 첨부파일 추출을 요청 스레드 밖에서 돌린다. false 면 그 자리에서 돌린다(테스트). */
    private boolean extractAsync = true;

    /** 추출을 돌리는 스레드 수. */
    private int extractThreads = 2;

    /**
     * 받는 중 · 추출 중으로 이 시간(분)보다 오래 남은 첨부파일은 받거나 추출하던 서버가 멈춘 것으로 보고 실패로 돌린다.
     * 추출 한 건이 걸리는 시간보다 넉넉히 길어야 한다(다른 서버가 추출하고 있는 것을 실패로 돌리지 않게).
     */
    private int extractStuckMinutes = 30;

    /** 면접 방에서 질문 하나에 실시간 꼬리 질문을 자동으로 추천하는 횟수(화면에 내려 주는 값. 문서에 정해진 값이 없어 설정으로 둔다). */
    private int followUpMax = 2;

    /** 유형이 있는 지원자를 마지막 면접일 + 이 날 수가 지나면 경력 화면 어디에서도 뺀다(API 명세 11.2. 줄은 지우지 않는다). */
    private int hideDays = 30;

    private Fake fake = new Fake();

    private Seed seed = new Seed();
    private Generation generation = new Generation();

    private View view = new View();
    private AttachmentApi attachmentApi = new AttachmentApi();

    /**
     * app.experienced.view.*: 채용 시스템의 뷰를 읽는 DB(source=view 일 때만 쓴다. 우리 DB 와 주소 · 계정이 다르다. `docs/experienced-view.md`).
     * 운영처럼 주소가 둘(주 · 예비)이면 접속 문자열 하나에 둘을 함께 적는다.
     */
    @Getter
    @Setter
    public static class View {
        /** 접속 문자열(JDBC URL). 환경변수 EXP_VIEW_DB_URL. */
        private String url = "";
        private String username = "";
        private String password = "";
        /** 뷰를 읽는 연결 수. 불러오기는 한 번에 하나만 돌므로 작게 둔다. */
        private int maxPoolSize = 2;
        /** 연결을 얻을 때까지 기다리는 시간(초). 주 DB 가 죽었을 때 오래 매달리지 않게 한다. */
        private int connectTimeoutSeconds = 10;
        /** 조회 하나가 끝날 때까지 기다리는 시간(초). */
        private int queryTimeoutSeconds = 120;
        /** 뷰 조회 SQL 을 적은 XML. 실제 뷰의 칸 이름이 다르면 이 파일의 `AS` 앞을 고친다. */
        private String mapperLocation = "classpath:recruit-view/ExperiencedViewQueryMapper.xml";
        private Names names = new Names();
    }

    /** app.experienced.view.names.*: 뷰 이름(지금 값은 지어낸 것이다. 사내에서 실제 이름으로 바꾼다. `스키마.뷰` 로 적어도 된다). */
    @Getter
    @Setter
    public static class Names {
        private String applicant = "V_EXP_APPLICANT";
        private String education = "V_EXP_EDUCATION";
        private String workCareer = "V_EXP_WORK_CAREER";
        private String researchCareer = "V_EXP_RESEARCH_CAREER";
        private String languageCert = "V_EXP_LANGUAGE_CERT";
        private String activity = "V_EXP_ACTIVITY";
        private String motivation = "V_EXP_MOTIVATION";
        private String attachment = "V_EXP_ATTACHMENT";
        private String interview = "V_EXP_INTERVIEW";
        private String interviewer = "V_EXP_INTERVIEWER";
    }

    /**
     * app.experienced.attachment-api.*: 첨부파일의 원본을 파일 키로 하나씩 받는 API(source=view 일 때만 쓴다).
     * 지금 모양은 지어낸 것이다(`GET {baseUrl}{path}`, 헤더에 키 하나, 응답은 파일 내용 그대로). 실제 API 가 다르면 `ExperiencedFileApiClient` 를 고친다.
     */
    @Getter
    @Setter
    public static class AttachmentApi {
        /** API 의 주소(끝의 `/` 없이). 환경변수 EXP_FILE_API_URL. */
        private String baseUrl = "";
        /** 파일 하나의 경로. `{fileKey}` 자리에 뷰가 준 원본 파일 키가 들어간다(예: `/files?key={fileKey}` 도 된다). 키는 인코딩해 넣는다(키 안의 `/` 는 %2F). */
        private String path = "/files/{fileKey}";
        /** 인증 키를 넣는 헤더 이름. 비우면 헤더를 넣지 않는다. */
        private String authHeader = "X-Api-Key";
        /** 인증 키. 환경변수 EXP_FILE_API_KEY. */
        private String authKey = "";
        private int connectTimeoutSeconds = 5;
        private int readTimeoutSeconds = 60;
        /** 이보다 큰 파일은 받지 않는다(받기 실패로 남는다). */
        private long maxBytes = 20L * 1024 * 1024;
    }

    /** app.experienced.generation.*: 사전 리포트 · 질문 만들기의 다시 시도(신입의 app.new-grad.generation 과 같은 뜻). */
    @Getter
    @Setter
    public static class Generation {
        /** 한 번 만들기에 시도하는 횟수(처음 + 다시 시도). 다 쓰면 실패다. */
        private int maxAttempts = 3;
        /** 오류가 난 뒤 다시 시도할 때까지 기다리는 시간(초). */
        private int retrySeconds = 300;
        /** 만드는 중인 채 이 시간(분)을 넘긴 줄은 서버가 멈춘 것으로 보고 오류로 친다. */
        private int staleMinutes = 30;
        /**
         * 고른 질문만 다시 만들기(범위 SELECTED)가 만드는 중인 채 이 분을 넘기면 멈춘 것으로 본다(2026-12-10). 고른 질문 ID 가 메모리에만 있어
         * 서버가 다시 뜨면 이어서 만들 수 없으므로 30분을 기다리지 않는다. Agent 호출 두 번(질문 · 예상 꼬리질문)의 제한 시간보다 길게 둔다.
         */
        private int selectedStaleMinutes = 12;
        /** 다시 시도할 줄 · 멈춘 줄을 보는 주기(ms). */
        private long pollMillis = 30000;
    }

    @Getter
    @Setter
    public static class Fake {
        /** 견본 지원자 수. */
        private int applicants = 24;
        /** 사용자 시드의 면접위원(E1002 · E1003 · E1004)을 견본 기술면접에 넣는다. local 에서 면접위원으로 로그인해 볼 때 쓴다. */
        private boolean demoInterviewers = true;
    }

    @Getter
    @Setter
    public static class Seed {
        /** local 에서 띄울 때 한 번 가져온 상태로 만든다(가져온 적이 없을 때만). */
        private boolean enabled = false;
    }
}
