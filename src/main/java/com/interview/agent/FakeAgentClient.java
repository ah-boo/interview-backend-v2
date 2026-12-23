package com.interview.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.FollowUpTestDtos;
import com.interview.agent.dto.ReportDetail;
import com.interview.common.json.Json;

/**
 * Agent 없이 도는 가짜 구현(app.agent.mode=fake). 테스트와 백엔드 단독 실행에 쓴다.
 * 입력으로부터 정해진 규칙으로 결과를 만든다(모델 호출 없음, model = "fake-llm").
 * 받은 요청을 기록해 두므로 테스트에서 "Agent 로 무엇이 나갔는지" 확인할 수 있다.
 */
@Component
@ConditionalOnProperty(name = "app.agent.mode", havingValue = "fake")
public class FakeAgentClient implements AgentClient {

    public static final String MODEL = "fake-llm";
    private static final int MAX_RECORDED = 200;

    private final List<Object> recorded = Collections.synchronizedList(new ArrayList<Object>());
    private final List<String> finalizedRooms = Collections.synchronizedList(new ArrayList<String>());

    /** 지금까지 받은 요청(오래된 순). */
    public List<Object> getRecorded() {
        synchronized (recorded) {
            return new ArrayList<Object>(recorded);
        }
    }

    public List<String> getFinalizedRooms() {
        synchronized (finalizedRooms) {
            return new ArrayList<String>(finalizedRooms);
        }
    }

    public void clearRecorded() {
        recorded.clear();
        finalizedRooms.clear();
    }

    private void record(Object request) {
        recorded.add(request);
        while (recorded.size() > MAX_RECORDED) {
            recorded.remove(0);
        }
    }

    @Override
    public boolean isUp() {
        return true;
    }

    private volatile AgentDtos.Health fakeHealth;

    /** 테스트용: health() 가 돌려줄 값을 정한다. null 이면 기본값(UP, llmStatus·sttStatus 없음). */
    public void setFakeHealth(AgentDtos.Health health) {
        this.fakeHealth = health;
    }

    @Override
    public AgentDtos.Health health() {
        AgentDtos.Health health = fakeHealth;
        return health != null ? health : new AgentDtos.Health("UP", null, null);
    }

    private volatile String heldJobTitle;
    private volatile java.util.concurrent.CountDownLatch briefingHold;

    /**
     * 테스트용: 그 직무명의 브리핑 호출을 latch 가 풀릴 때까지(최대 30초) 붙잡아 둔다. "브리핑 작업이 도는 중"을 만들 때 쓴다.
     * latch 가 null 이면 붙잡지 않는다.
     */
    public void holdBriefingsOf(String jobTitle, java.util.concurrent.CountDownLatch latch) {
        this.heldJobTitle = jobTitle;
        this.briefingHold = latch;
    }

    private volatile String failingJobTitle;

    /** 테스트용: 그 직무명의 브리핑 호출을 실패시킨다(Agent 가 응답하지 않을 때의 다시 시도 · 실패를 볼 때). null 이면 실패시키지 않는다. */
    public void failBriefingsOf(String jobTitle) {
        this.failingJobTitle = jobTitle;
    }

    @Override
    public AgentDtos.BriefingResponse createBriefing(AgentDtos.BriefingRequest request) {
        record(request);
        // 앞 면접의 결과(previousInterviews. 2026-12-21)는 받은 요청에 남기기만 한다(getRecorded). 견본 응답은 그것으로 달라지지 않는다
        String failing = failingJobTitle;
        if (failing != null && failing.equals(request.getJobTitle())) {
            throw new AgentException(AgentException.AGENT_UNAVAILABLE, "Agent 가 응답하지 않습니다. (가짜 장애)", null);
        }
        java.util.concurrent.CountDownLatch hold = briefingHold;
        if (hold != null && heldJobTitle != null && heldJobTitle.equals(request.getJobTitle())) {
            try {
                hold.await(30, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        // 프로필은 대상 조건과 같은 이름이다(API 명세 4.1. 2026-12-16): 신입 「학력사항.전공명」, 경력 「학력.전공」
        java.util.Map<String, Object> profile = request.getCandidate() == null || request.getCandidate().getProfile() == null
                ? new java.util.LinkedHashMap<String, Object>() : request.getCandidate().getProfile();
        List<String> majors = values(profile, "학력사항", "전공명");
        majors.addAll(values(profile, "학력", "전공"));
        String major = majors.isEmpty() ? null : majors.get(0);

        ObjectNode summary = Json.object();
        summary.put("headline", (major == null ? "" : major + " 전공의 ") + request.getJobTitle() + " 지원자");
        ArrayNode keyPoints = summary.putArray("keyPoints");
        if (major != null) {
            keyPoints.add("전공: " + major);
        }
        List<String> projects = values(profile, "대내외활동", "활동상세설명");
        projects.addAll(values(profile, "연구경력", "연구내용"));
        for (String p : projects) {
            keyPoints.add("프로젝트: " + cut(p, 60));
        }
        List<String> certificates = values(profile, "어학및자격사항", "자격종류");
        certificates.addAll(values(profile, "어학자격", "종류"));
        if (!certificates.isEmpty()) {
            keyPoints.add("자격증: " + certificates);
        }
        summary.putArray("strengths").add("직무와 관련된 프로젝트 경험이 있습니다.");
        summary.putArray("checkPoints").add("프로젝트에서 본인이 직접 한 일의 범위");
        ArrayNode timeline = summary.putArray("timeline");
        for (java.util.Map<?, ?> c : rows(profile, "근무경력")) {
            ObjectNode item = timeline.addObject();
            item.put("period", text(c, "입사일") + " ~ " + (text(c, "퇴사일").isEmpty() ? "재직 중" : text(c, "퇴사일")));
            item.put("text", cut(text(c, "담당업무"), 60));
        }
        for (java.util.Map<?, ?> c : rows(profile, "경력사항")) {
            ObjectNode item = timeline.addObject();
            item.put("period", "");
            item.put("text", cut(text(c, "경력상세설명"), 60));
        }

        AgentDtos.BriefingResponse response = new AgentDtos.BriefingResponse();
        response.setSummary(summary);
        List<String> parts = request.getParts() == null ? new ArrayList<String>() : request.getParts();
        // 신입 면접 종류별 요약 · 확인할 점에서 만드는 질문(API 명세 4.1. 2026-12-14): 질문 유형마다 한 칸 · 한 건 · 질문 하나
        List<String> typeNames = new ArrayList<String>();
        if (request.getQuestionSetting() != null && request.getQuestionSetting().getTypes() != null) {
            for (AgentDtos.QuestionTypePart t : request.getQuestionSetting().getTypes()) {
                typeNames.add(t.getName());
            }
        }
        if (parts.contains("KIND_SUMMARY")) {
            ObjectNode kind = Json.object();
            // 면접 종류별 학력 · 경력 요약(API 명세 4.1. 2026-12-15)
            ObjectNode career = kind.putObject("career");
            career.put("headline", (major == null ? "전공 미상" : major + " 전공") + " · " + request.getInterviewType() + " 면접에서 볼 이력");
            career.put("text", "지원서에 적은 학력 · 경력 · 활동 가운데 이 면접과 관계있는 것을 모았다.");
            ArrayNode items = kind.putArray("items");
            for (String name : typeNames) {
                ObjectNode item = items.addObject();
                item.put("questionTypeName", name);
                item.put("summary", name + ": " + (major == null ? "" : major + " 전공이고 ") + "지원서에 관련 경험을 적었다.");
                // 근거는 「지원자 정보.항목」 이름(ApplicantSources. API 명세 4.1): 신입은 에세이, 경력은 근무경력
                item.putArray("sources").add(request.getTrack() == com.interview.agentconfig.dto.Track.EXPERIENCED ? "근무경력.담당업무" : "에세이.에세이1");
            }
            response.setKindSummary(kind);
        }
        if (parts.contains("CHECK_POINTS")) {
            // 질문을 고를 차례(API 명세 4.1): 모자랄 때만이 아닌 것을 순위 순으로, 모자랄 때만은 맨 뒤(가짜는 같은 순위 안의 차례를 바꾸지 않는다)
            for (String name : pickOrder(request, typeNames)) {
                response.getCheckPoints().add(new AgentDtos.CheckPointPart(name, name + "에서 본인이 한 범위",
                        name + "와 관계있는 경험에서 본인이 직접 맡은 일과 그 결과를 확인한다."));
            }
        }
        if (request.getCheckPoints() != null && (parts.isEmpty() || parts.contains("QUESTIONS"))) {
            // 저장된 확인할 점에서 질문을 만든다: 앞에서부터 확인할 점 하나에 질문 하나
            int limit = request.getQuestionCount() == null ? 0 : request.getQuestionCount().getJd() + request.getQuestionCount().getResume();
            int predictedFollowUps = request.getPredictedFollowUps() == null ? 0 : request.getPredictedFollowUps();
            for (AgentDtos.CheckPointPart point : request.getCheckPoints()) {
                String name = point.getQuestionTypeName();
                if (response.getQuestions().size() < limit) {
                    String mark = request.getPersona() != null && request.getPersona().getName() != null ? "[" + request.getPersona().getName() + "] " : "";
                    AgentDtos.GeneratedQuestion q = new AgentDtos.GeneratedQuestion("RESUME", name,
                            mark + name + "와 관련해 직접 맡았던 일과 그 결과를 구체적으로 말씀해 주세요.", "확인할 점 확인");
                    for (int n = 1; n <= predictedFollowUps; n++) {
                        q.getFollowUps().add(name + " 질문의 예상 꼬리질문 " + n + ": 그 일에서 어려웠던 점을 말해 주세요.");
                    }
                    // 첫 질문 지수 · 예상 답변 유형 · 평가 가이드(2026-12-15): 차례마다 다른 지수
                    q.setFirstScore(Integer.valueOf(Math.max(40, 92 - 11 * (response.getQuestions().size() + 1))));
                    q.getAnswerTypes().add("경험을 구체적으로 설명");
                    q.getAnswerTypes().add("팀 성과 위주로 설명");
                    q.getGuide().add("본인이 직접 한 일과 판단 근거를 설명하는가");
                    q.getGuide().add("결과를 숫자나 사실로 말하는가");
                    response.getQuestions().add(q);
                }
            }
            response.setModel(MODEL);
            return response;
        }
        if (!parts.isEmpty() && !parts.contains("QUESTIONS") && !parts.contains("SUMMARY")) {
            response.setModel(MODEL);
            return response;
        }
        int jd = request.getQuestionCount() == null ? 4 : request.getQuestionCount().getJd();
        int resume = request.getQuestionCount() == null ? 6 : request.getQuestionCount().getResume();
        for (int i = 1; i <= jd; i++) {
            response.getQuestions().add(new AgentDtos.GeneratedQuestion("JD", "직무",
                    request.getJobTitle() + " 직무에서 중요하다고 보는 역량 " + i + "번은 무엇이고, 어떻게 길러 왔습니까?", "직무 이해도 확인"));
        }
        List<String> essayTopics = new ArrayList<String>();
        for (int n = 1; n <= 4; n++) {
            if (!values(profile, "에세이", "에세이" + n).isEmpty()) {
                List<String> topic = values(profile, "에세이", "에세이주제" + n);
                essayTopics.add(topic.isEmpty() ? "" : topic.get(0));
            }
        }
        for (int i = 1; i <= resume; i++) {
            String basis;
            if (!essayTopics.isEmpty()) {
                basis = "자기소개서의 '" + essayTopics.get((i - 1) % essayTopics.size()) + "'";
            } else {
                basis = "이력서";
            }
            response.getQuestions().add(new AgentDtos.GeneratedQuestion("RESUME", "경험",
                    basis + "에 적은 내용 중 " + i + "번째로 강조하고 싶은 경험을 구체적으로 설명해 주세요.", "서류 내용의 사실 확인"));
        }
        // 페르소나가 오면 질문 앞에 그 이름을 붙인다(가짜 표시. 실제 Agent 는 질문의 표현을 바꾼다).
        if (request.getPersona() != null && request.getPersona().getName() != null) {
            for (AgentDtos.GeneratedQuestion q : response.getQuestions()) {
                q.setText("[" + request.getPersona().getName() + "] " + q.getText());
            }
        }
        // 요청에 predictedFollowUps 가 있으면 질문마다 그 수만큼 예상 꼬리질문을 붙인다.
        int predicted = request.getPredictedFollowUps() == null ? 0 : request.getPredictedFollowUps();
        if (predicted > 0) {
            int questionNo = 0;
            for (AgentDtos.GeneratedQuestion q : response.getQuestions()) {
                questionNo++;
                for (int n = 1; n <= predicted; n++) {
                    q.getFollowUps().add(questionNo + "번 질문의 예상 꼬리질문 " + n + ": 그 답에서 본인이 직접 한 일을 더 구체적으로 말해 주세요.");
                }
            }
        }
        response.setModel(MODEL);
        return response;
    }

    @Override
    public AgentDtos.EvaluationResponse evaluate(AgentDtos.EvaluationRequest request) {
        record(request);
        List<Integer> candidateSeqs = new ArrayList<Integer>();
        for (AgentDtos.TranscriptLine line : request.getTranscript()) {
            if ("CANDIDATE".equals(line.getSpeaker()) && candidateSeqs.size() < 2) {
                candidateSeqs.add(line.getSeq());
            }
        }
        AgentDtos.EvaluationResponse response = new AgentDtos.EvaluationResponse();
        int index = 0;
        for (AgentDtos.CriterionItem c : request.getCriteria()) {
            int score = Math.max(1, Math.min(c.getMaxScore(), c.getMaxScore() - 1 - (index++ % 2)));
            response.getScores().add(new AgentDtos.ScoreItem(c.getCode(), score,
                    c.getName() + " 항목은 답변 " + candidateSeqs + " 을 근거로 판단했습니다. (참고용 가짜 평가)",
                    new ArrayList<Integer>(candidateSeqs)));
        }
        response.setOverallComment("전사 " + request.getTranscript().size() + "개 발화를 바탕으로 한 참고 평가입니다. (가짜 모델)");
        response.setModel(MODEL);
        return response;
    }

    @Override
    public AgentDtos.ReportResponse createReport(AgentDtos.ReportRequest request) {
        record(request);
        boolean detailed = request.getDetail() == ReportDetail.DETAILED;
        ObjectNode content = Json.object();
        content.put("headline", request.getJobTitle() + " 총평 (" + request.getBasis() + ")");
        content.put("overallComment", "전사 " + request.getTranscript().size() + "개 발화 기준입니다. 질문 의도에 맞게 답했고, "
                + "경험을 구체적인 수치로 설명했습니다. 일부 답변은 본인 기여 범위가 불분명했습니다. (가짜 모델)");
        content.putArray("strengths").add("경험을 구체적으로 설명함").add("질문 의도를 정확히 파악함");
        content.putArray("concerns").add("본인 기여 범위가 불분명한 답변이 있음");
        ArrayNode qa = content.putArray("qaHighlights");
        AgentDtos.TranscriptLine lastQuestion = null;
        for (AgentDtos.TranscriptLine line : request.getTranscript()) {
            if ("INTERVIEWER".equals(line.getSpeaker())) {
                lastQuestion = line;
            } else if ("CANDIDATE".equals(line.getSpeaker()) && lastQuestion != null && qa.size() < 3) {
                ObjectNode item = qa.addObject();
                item.put("question", lastQuestion.getText());
                item.put("answerSummary", cut(line.getText(), 80));
                item.putArray("seqs").add(lastQuestion.getSeq()).add(line.getSeq());
                lastQuestion = null;
            }
        }
        ArrayNode competencies = content.putArray("competencies");
        ArrayNode careerChecks = content.putArray("careerChecks");
        ArrayNode nextRoundChecks = content.putArray("nextRoundChecks");
        ArrayNode risks = content.putArray("risks");
        if (detailed) {
            ObjectNode comp = competencies.addObject();
            comp.put("name", "직무 전문성");
            comp.put("assessment", "담당했던 업무를 구조적으로 설명했습니다.");
            comp.putArray("evidence").add("전사에서 확인된 답변");
            ObjectNode check = careerChecks.addObject();
            check.put("claim", "이력서의 주요 프로젝트를 주도했다는 주장");
            check.put("finding", "면접에서 역할과 의사결정 과정을 설명해 대체로 확인됨");
            nextRoundChecks.add("협업 방식과 갈등 해결 사례");
            for (AgentDtos.PreviousRound prev : request.getPreviousRounds()) {
                nextRoundChecks.add("이전 차수(" + prev.getType() + ")에서 남은 확인 사항 재검토");
            }
            risks.add("이직 사유에 대한 설명이 짧았음");
        }
        content.set("checkResults", detailed ? checkResults(request) : Json.array());
        AgentDtos.ReportResponse response = new AgentDtos.ReportResponse();
        response.setContent(content);
        response.setModel(MODEL);
        return response;
    }

    /** 확인할 점마다 하나: 지원자의 말이 있으면 확인됨 · 일부 확인 · 확인 안 됨을 차례로, 없으면 모두 확인 안 됨. */
    private static ArrayNode checkResults(AgentDtos.ReportRequest request) {
        AgentDtos.TranscriptLine answer = null;
        for (AgentDtos.TranscriptLine line : request.getTranscript()) {
            if ("CANDIDATE".equals(line.getSpeaker())) {
                answer = line;
            }
        }
        ArrayNode out = Json.array();
        for (AgentDtos.CheckPointPart point : request.getCheckPoints()) {
            int turn = answer == null ? 2 : out.size() % 3;
            ObjectNode o = out.addObject();
            o.put("questionTypeName", point.getQuestionTypeName());
            o.put("title", point.getTitle());
            o.put("status", turn == 0 ? "CONFIRMED" : turn == 1 ? "PARTIAL" : "NOT_CONFIRMED");
            o.put("finding", turn == 0 ? "맡은 범위를 사례로 설명했습니다. (가짜 모델)"
                    : turn == 1 ? "일부만 답했고 근거는 설명하지 않았습니다. (가짜 모델)" : "면접에서 이 점을 확인할 답변이 없었습니다.");
            o.put("quote", turn == 2 ? "" : cut(answer.getText(), 80));
            ArrayNode seqs = o.putArray("seqs");
            if (turn != 2) {
                seqs.add(answer.getSeq());
            }
        }
        return out;
    }

    @Override
    public AgentDtos.FinalizeResponse finalizeRoom(String roomId, boolean postStt) {
        finalizedRooms.add(roomId);
        return new AgentDtos.FinalizeResponse(true, postStt, "MEMORY_ONLY");
    }

    private volatile AgentDtos.StatsResponse fakeStats;
    private volatile boolean statsDown;

    /** 테스트용: stats() 가 돌려줄 값을 정한다. null 이면 기본값(방 없음). */
    public void setFakeStats(AgentDtos.StatsResponse stats) {
        this.fakeStats = stats;
    }

    /** 테스트용: true 면 stats() 가 Agent 가 죽은 것처럼 실패한다. */
    public void setStatsDown(boolean statsDown) {
        this.statsDown = statsDown;
    }

    @Override
    public AgentDtos.StatsResponse stats() {
        if (statsDown) {
            throw new AgentException(AgentException.AGENT_UNAVAILABLE, "Agent 통계를 읽을 수 없습니다. (가짜 장애)", null);
        }
        AgentDtos.StatsResponse stats = fakeStats;
        if (stats != null) {
            return stats;
        }
        AgentDtos.StatsResponse empty = new AgentDtos.StatsResponse();
        empty.setInstanceId("fake-agent");
        return empty;
    }

    /** 꼬리 질문 테스트가 돌려주는 글(정해 둔 글이다. 실제 Agent 는 답변을 읽고 만든다). 프런트엔드 모의 데이터의 followUpSamples 와 같다. */
    private static final String[] FOLLOW_UP_SAMPLES = { "그 일에서 본인이 직접 맡은 부분은 무엇이었나요?", "결과를 숫자로 말한다면 어느 정도였나요?",
            "그 방법을 고른 이유와, 함께 검토한 다른 방법은 무엇이었나요?" };

    /** 고른 예상 꼬리질문만 다시 만들기(가짜): 질문마다 count 만큼, 그대로 둘 것과 다른 글을 만든다. */
    @Override
    public com.interview.agent.dto.FollowUpRedoDtos.Response regenerateFollowUps(com.interview.agent.dto.FollowUpRedoDtos.Request request) {
        record(request);
        com.interview.agent.dto.FollowUpRedoDtos.Response response = new com.interview.agent.dto.FollowUpRedoDtos.Response();
        response.setModel("fake-agent");
        int n = 0;
        for (com.interview.agent.dto.FollowUpRedoDtos.Question q : request.getQuestions()) {
            com.interview.agent.dto.FollowUpRedoDtos.Item item = new com.interview.agent.dto.FollowUpRedoDtos.Item();
            for (int i = 0; i < q.getCount(); i++) {
                n++;
                item.getFollowUps().add("다시 만든 예상 꼬리질문 " + n + ": 그 답에서 가장 자신 있는 부분을 다시 설명해 주세요.");
            }
            response.getQuestions().add(item);
        }
        return response;
    }

    /** 말투만 바꾸기(가짜. 2026-12-15): 앞의 페르소나 표시를 떼고 이 페르소나 표시를 붙인다. 수 · 순서는 그대로. */
    @Override
    public com.interview.agent.dto.RestyleDtos.Response restyle(com.interview.agent.dto.RestyleDtos.Request request) {
        record(request);
        String mark = request.getPersona() != null && request.getPersona().getName() != null ? "[" + request.getPersona().getName() + "] " : "";
        com.interview.agent.dto.RestyleDtos.Response response = new com.interview.agent.dto.RestyleDtos.Response();
        response.setModel("fake-agent");
        for (com.interview.agent.dto.RestyleDtos.Question q : request.getQuestions()) {
            List<String> follows = new ArrayList<String>();
            for (String f : q.getFollowUps()) {
                follows.add(mark + unmark(f));
            }
            response.getQuestions().add(new com.interview.agent.dto.RestyleDtos.Question(mark + unmark(q.getText()), follows));
        }
        return response;
    }

    private static String unmark(String text) {
        if (text != null && text.startsWith("[") && text.contains("] ")) {
            return text.substring(text.indexOf("] ") + 2);
        }
        return text;
    }

    @Override
    public FollowUpTestDtos.Response followUpTest(FollowUpTestDtos.Request request) {
        record(request);
        FollowUpTestDtos.Response response = new FollowUpTestDtos.Response();
        for (int i = 0; i < FOLLOW_UP_SAMPLES.length && i < request.getCount(); i++) {
            response.getItems().add(FOLLOW_UP_SAMPLES[i]);
        }
        return response;
    }

    private static String cut(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
    /** 가짜의 확인할 점 차례: 모자랄 때만이 아닌 것을 순위 순으로, 모자랄 때만은 맨 뒤(같은 순위 안에서는 질문 유형 순서). */
    private static List<String> pickOrder(AgentDtos.BriefingRequest request, List<String> names) {
        final java.util.Map<String, AgentDtos.QuestionTypePart> byName = new java.util.HashMap<String, AgentDtos.QuestionTypePart>();
        if (request.getQuestionSetting() != null && request.getQuestionSetting().getTypes() != null) {
            for (AgentDtos.QuestionTypePart t : request.getQuestionSetting().getTypes()) {
                byName.put(t.getName(), t);
            }
        }
        final List<String> base = new ArrayList<String>(names);
        List<String> out = new ArrayList<String>(names);
        java.util.Collections.sort(out, new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int c = Integer.compare(fill(byName.get(a)), fill(byName.get(b)));
                c = c != 0 ? c : Integer.compare(rank(byName.get(a), base.indexOf(a)), rank(byName.get(b), base.indexOf(b)));
                return c != 0 ? c : Integer.compare(base.indexOf(a), base.indexOf(b));
            }
        });
        return out;
    }

    private static int fill(AgentDtos.QuestionTypePart t) {
        return t != null && Boolean.TRUE.equals(t.getOnlyFill()) ? 1 : 0;
    }

    private static int rank(AgentDtos.QuestionTypePart t, int index) {
        return t != null && t.getRank() != null ? t.getRank().intValue() : index + 1;
    }

    /** 프로필의 지원자 정보 하나의 줄(한 줄짜리도 목록으로). */
    private static List<java.util.Map<?, ?>> rows(java.util.Map<String, Object> profile, String source) {
        List<java.util.Map<?, ?>> out = new ArrayList<java.util.Map<?, ?>>();
        Object v = profile.get(source);
        if (v instanceof java.util.Map) {
            out.add((java.util.Map<?, ?>) v);
        } else if (v instanceof List) {
            for (Object r : (List<?>) v) {
                out.add((java.util.Map<?, ?>) r);
            }
        }
        return out;
    }

    private static List<String> values(java.util.Map<String, Object> profile, String source, String field) {
        List<String> out = new ArrayList<String>();
        for (java.util.Map<?, ?> r : rows(profile, source)) {
            if (!text(r, field).isEmpty()) {
                out.add(text(r, field));
            }
        }
        return out;
    }

    private static String text(java.util.Map<?, ?> row, String field) {
        return row.get(field) == null ? "" : String.valueOf(row.get(field));
    }
}
