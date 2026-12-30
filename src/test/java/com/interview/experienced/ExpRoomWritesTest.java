package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.experienced.room.entity.ExpInterviewUtterance;
import com.interview.experienced.room.repository.ExpFollowUpRecommendationRepository;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.room.repository.ExpInterviewUtteranceRepository;
import com.interview.experienced.room.repository.ExpQuestionAskedMarkRepository;
import com.interview.experienced.room.service.ExpRoomCallbacks;
import com.interview.support.ApiTestSupport;

/**
 * 경력 면접 방의 겹치는 쓰기(2차 테스트 N3 · N19). 설계의 함수 유니크 인덱스는 schema.sql 에 없으므로 서버가 막는다(ExpRoomAccess.lock):
 * 함께 열어도 방은 하나, 같은 표시 · 채택이 겹쳐도 한 줄(500 이 나지 않는다), Agent 가 같은 추천(clientId)을 다시 보내도 한 줄,
 * 받아 적은 말의 question_id 칸에는 준비된 질문(EQI)만 넣는다.
 * 다른 테스트가 쓰지 않게 앞으로 있을 면접 가운데 가장 늦은 것을 쓴다(방을 시작하지 않아도 되는 일만 한다).
 */
class ExpRoomWritesTest extends ApiTestSupport {

    @Autowired
    private ExpQuestionAskedMarkRepository markRepository;
    @Autowired
    private ExpFollowUpRecommendationRepository recommendationRepository;
    @Autowired
    private ExpInterviewUtteranceRepository utteranceRepository;
    @Autowired
    private ExpInterviewSessionRepository sessionRepository;

    @Test
    void overlappingWritesLeaveOneRow() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, "/api/v1/experienced/applicant-sync", null).expect(200);
        String today = com.interview.common.Times.today().toString();
        JsonNode row = null;
        for (JsonNode x : apiGet(admin, "/api/v1/experienced/schedule").expect(200).json.get("items")) {
            // 기술면접을 고른다: HR면접의 질문은 기술면접이 끝난 뒤에 만들어져(2026-12-21) 아직 없을 수 있다
            if ("TECH".equals(x.get("interviewType").asText())
                    && x.get("date").asText().compareTo(today) > 0 && "SCHEDULED".equals(x.get("status").asText()) && !x.get("kindMissing").asBoolean()
                    && x.get("interviewers").size() >= 2 && (row == null || x.get("date").asText().compareTo(row.get("date").asText()) >= 0)) {
                row = x;
            }
        }
        assertThat(row).isNotNull();
        final String key = row.get("interviewId").asText();
        final String firstNo = row.get("interviewers").get(0).get("employeeNo").asText();
        final String first = login(firstNo);
        final String second = login(row.get("interviewers").get(1).get("employeeNo").asText());

        // 두 사람이 함께 여러 번 열어도 방은 하나
        List<Result> opened = together(8, new Call() {
            @Override
            public Result call(int i) throws Exception {
                return api(HttpMethod.POST, i % 2 == 0 ? first : second, "/api/v1/interviews/" + key + "/room", null);
            }
        });
        final String roomId = opened.get(0).json.get("id").asText();
        for (Result r : opened) {
            assertThat(r.json.get("id").asText()).isEqualTo(roomId);
        }
        assertThat(sessionRepository.findAll().stream().filter(s -> key.equals(s.getInterviewId()) && !s.isDeleted()).count()).isEqualTo(1);

        // Agent 가 같은 추천(id)을 다시 보내면 새로 저장하지 않는다(같은 묶음 안에서도)
        final String agentUrl = "/internal/v1/interviews/" + key;
        String once = "{\"basedOnSeq\":1,\"items\":[{\"id\":\"w-1\",\"text\":\"맡은 역할은 무엇이었나요?\",\"origin\":\"LIVE\",\"questionId\":null},"
                + "{\"id\":\"w-1\",\"text\":\"맡은 역할은 무엇이었나요?\",\"origin\":\"LIVE\",\"questionId\":null}]}";
        assertThat(internal(HttpMethod.POST, agentUrl + "/follow-ups", once).expect(200).json.get("saved").asInt()).isEqualTo(1);
        assertThat(internal(HttpMethod.POST, agentUrl + "/follow-ups", once).expect(200).json.get("saved").asInt()).isZero();
        assertThat(recommendationRepository.findByInterviewSessionIdOrderByIdAsc(roomId)).hasSize(1);
        final String recId = recommendationRepository.findByInterviewSessionIdOrderByIdAsc(roomId).get(0).getId();
        // 추천에 지시문 판을 남긴다(12/14 설계 공통 규칙 B4. 2026-12-15). 모델 이름은 Agent 가 보내지 않는다
        assertThat(recommendationRepository.findByInterviewSessionIdOrderByIdAsc(roomId).get(0).getPromptVersion()).isEqualTo(ExpRoomCallbacks.PROMPT_FOLLOW_UP);

        // 같은 채택이 겹쳐 들어와도 500 이 나지 않는다
        for (Result r : together(6, new Call() {
            @Override
            public Result call(int i) throws Exception {
                return api(HttpMethod.POST, second, "/api/v1/follow-ups/" + recId + "/use", "{\"method\":\"CLICK\"}");
            }
        })) {
            r.expect(200);
        }

        // 같은 물었음 표시가 겹쳐 들어와도 한 줄
        await("그 면접의 질문", new java.util.concurrent.Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return Boolean.valueOf(apiGet(first, "/api/v1/interviews/" + key + "/questions").expect(200).json.get("items").size() > 0);
            }
        });
        final String qid = apiGet(first, "/api/v1/interviews/" + key + "/questions").expect(200).json.get("items").get(0).get("id").asText();
        final String body = "{\"interviewId\":\"" + key + "\",\"asked\":true}";
        for (Result r : together(8, new Call() {
            @Override
            public Result call(int i) throws Exception {
                return api(HttpMethod.PATCH, first, "/api/v1/questions/" + qid, body);
            }
        })) {
            r.expect(200);
        }
        assertThat(markRepository.findByUserIdAndQuestionIdIn(firstNo, java.util.Collections.singletonList(qid))).hasSize(1);

        // 방 정보(18.6): 숨겨 둔 예상 꼬리 질문도 그 준비된 질문의 follow_ups 로 함께 싣는다
        setStatus(roomId, com.interview.experienced.room.entity.ExpInterviewSession.LIVE); // 앞으로의 면접이라 시작 단추로는 열 수 없다
        final String ticket = api(HttpMethod.POST, first, "/api/v1/rooms/" + roomId + "/ticket", "{\"audio\":true}").expect(200).json.get("ticket").asText();
        JsonNode context = internal(HttpMethod.GET, agentUrl + "/live-context", null).expect(200).json;
        JsonNode parent = null;
        for (JsonNode q : context.get("questions")) {
            parent = parent == null && q.get("follow_ups").size() > 0 && !qid.equals(q.get("question_id").asText()) ? q : parent;
        }
        assertThat(parent).as("예상 꼬리 질문이 딸린 준비된 질문").isNotNull();
        final String parentId = parent.get("question_id").asText();
        final String expectedId = parent.get("follow_ups").get(0).get("follow_up_id").asText();
        assertThat(parent.get("evaluation_guide").isTextual()).isTrue(); // Agent 는 null 인 글 칸을 받지 않는다

        // 입장권 확인(18.6): 그 면접의 방에서 받은 것만 통한다
        JsonNode valid = internal(HttpMethod.POST, agentUrl + "/ticket/verify", "{\"ticket\":\"" + ticket + "\"}").expect(200).json;
        assertThat(valid.get("valid").asBoolean()).isTrue();
        assertThat(valid.get("can_send_audio").asBoolean()).isTrue();
        assertThat(valid.get("interviewer_id").asText()).isEqualTo(firstNo);
        String listening = api(HttpMethod.POST, second, "/api/v1/rooms/" + roomId + "/ticket", "{\"audio\":false}").expect(200).json.get("ticket").asText();
        assertThat(internal(HttpMethod.POST, agentUrl + "/ticket/verify", "{\"ticket\":\"" + listening + "\"}").expect(200).json.get("can_send_audio")
                .asBoolean()).isFalse();
        for (String url : new String[] { agentUrl, "/internal/v1/interviews/EIV2099010199999999" }) {
            String wrong = agentUrl.equals(url) ? ticket.substring(0, ticket.length() - 4) + "AAAA" : ticket;
            assertThat(internal(HttpMethod.POST, url + "/ticket/verify", "{\"ticket\":\"" + wrong + "\"}").expect(200).json.get("valid").asBoolean()).isFalse();
        }
        assertThat(internal(HttpMethod.POST, agentUrl + "/ticket/verify", "{}").expect(200).json.get("valid").asBoolean()).isFalse();

        // 받아 적은 말의 question_id: 준비된 질문은 남기고, 채택한 추천(EFR) · 모르는 ID 는 비운다
        internal(HttpMethod.POST, agentUrl + "/utterances", utterance(1, parentId)).expect(200);
        internal(HttpMethod.POST, agentUrl + "/utterances", utterance(2, recId)).expect(200);
        internal(HttpMethod.POST, agentUrl + "/utterances", utterance(3, "EQI2099010199999999")).expect(200);
        List<String> stored = new ArrayList<String>();
        for (ExpInterviewUtterance u : live(roomId)) {
            stored.add(u.getQuestionId());
        }
        assertThat(stored).containsExactly(parentId, null, null);

        // 준비된 질문을 물었으면(1번 발화) 서버가 그 예상 꼬리 질문을 추천으로 넣는다(PREPARED). 다시 표시해도 한 번뿐이다
        api(HttpMethod.PATCH, second, "/api/v1/questions/" + parentId, body).expect(200);
        int prepared = 0;
        String preparedRec = null;
        for (com.interview.experienced.room.entity.ExpFollowUpRecommendation r : recommendationRepository.findByInterviewSessionIdOrderByIdAsc(roomId)) {
            if ("PREPARED".equals(r.getOriginKind())) {
                prepared++;
                assertThat(r.getQuestionId()).as("그 예상 꼬리 질문의 부모 질문").isEqualTo(parentId);
                assertThat(r.getAgentRecommendationKey()).isEqualTo("p-" + r.getPreparedQuestionId());
                assertThat(r.getUtteranceId()).as("물은 말").isNotNull();
                assertThat(r.getPromptVersion()).isNull();
                preparedRec = expectedId.equals(r.getPreparedQuestionId()) ? r.getId() : preparedRec;
            }
        }
        assertThat(prepared).isEqualTo(parent.get("follow_ups").size());
        assertThat(preparedRec).isNotNull();
        assertThat(api(HttpMethod.POST, first, "/api/v1/follow-ups/" + preparedRec + "/use", null).expect(200).json.get("id").asText()).isEqualTo(expectedId);

        // 표가 받지 않는 값이 와도 말을 잃지 않는다(설계의 CHECK · raw_text 는 비지 않는다):
        // 모르는 화자는 UNKNOWN, 모르는 판정 방법 · NONE 은 비우고, 말이 빈 줄은 저장하지 않으며, 원문이 비고 보정 글만 있으면 그 글을 원문으로 둔다
        String[] odd = { line(4, "HOST", "MAGIC", "모르는 값의 말", "모르는 값의 말."), line(5, "CANDIDATE", "LLM", "", ""),
                line(6, "CANDIDATE", "NONE", "   ", "보정 글만"), line(7, "", "LLM", "화자 없는 말", ""), line(8, "CANDIDATE", "FIXED_ROLE", "고정한 역할", "") };
        int saved = 0;
        for (String one : odd) {
            saved += internal(HttpMethod.POST, agentUrl + "/utterances", one).expect(200).json.get("saved").asInt();
        }
        assertThat(saved).isEqualTo(4);
        List<String> lines = new ArrayList<String>();
        for (ExpInterviewUtterance u : live(roomId)) {
            if (u.getSequenceNumber().intValue() >= 4) {
                lines.add(u.getSequenceNumber() + "|" + u.getSpeaker() + "|" + u.getSpeakerMethod() + "|" + u.getRawText());
            }
        }
        assertThat(lines).containsExactly("4|UNKNOWN|null|모르는 값의 말", "6|CANDIDATE|null|보정 글만", "7|UNKNOWN|LLM|화자 없는 말", "8|CANDIDATE|CHANNEL|고정한 역할");

        // 겹쳐 들어온 같은 순번은 한 줄(유니크가 없다. 2026-12-17)
        for (Result r : together(4, new Call() {
            @Override
            public Result call(int i) throws Exception {
                return internal(HttpMethod.POST, agentUrl + "/utterances", line(9, "CANDIDATE", "LLM", "겹친 말", "겹친 말."));
            }
        })) {
            r.expect(200);
        }
        assertThat(live(roomId)).hasSize(8);

        // 모두 나갔다 다시 들어오면 Agent 는 새 방을 열고 순번을 1부터 다시 센다(18.6): 앞의 말은 0 이하로 밀려 그대로 남는다
        int askedAt = markRepository.findByUserIdAndQuestionIdIn(firstNo, java.util.Collections.singletonList(parentId)).get(0).getAskedAtSequenceNumber();
        internal(HttpMethod.GET, agentUrl + "/live-context", null).expect(200);
        internal(HttpMethod.POST, agentUrl + "/utterances", line(1, "CANDIDATE", "MANUAL", "다시 들어온 뒤의 말", "")).expect(200);
        List<Integer> seqs = new ArrayList<Integer>();
        for (ExpInterviewUtterance u : live(roomId)) {
            seqs.add(u.getSequenceNumber());
        }
        assertThat(seqs).containsExactly(-8, -7, -6, -5, -3, -2, -1, 0, 1);
        assertThat(markRepository.findByUserIdAndQuestionIdIn(firstNo, java.util.Collections.singletonList(parentId)).get(0).getAskedAtSequenceNumber())
                .as("물은 때도 함께 밀린다").isEqualTo(askedAt - 9);

        // 리포트에 쓰는 기록(18.6): 물었음으로 표시한 질문과 손으로 고친 말만
        JsonNode report = internal(HttpMethod.GET, agentUrl + "/report-context", null).expect(200).json;
        assertThat(report.get("asked_questions").toString()).contains("\"question_id\":\"" + parentId + "\"").contains("PREPARED");
        assertThat(report.get("speaker_fixes")).hasSize(1);
        assertThat(report.get("speaker_fixes").get(0).get("text").asText()).isEqualTo("다시 들어온 뒤의 말");
        setStatus(roomId, com.interview.experienced.room.entity.ExpInterviewSession.CREATED); // 다른 테스트가 같은 DB 를 쓴다
    }

    private void setStatus(String roomId, String status) {
        com.interview.experienced.room.entity.ExpInterviewSession room = sessionRepository.findById(roomId).get();
        room.setSessionStatus(status);
        room.setStartedAt("CREATED".equals(status) ? null : com.interview.common.Times.now());
        sessionRepository.save(room);
    }

    private List<ExpInterviewUtterance> live(String roomId) {
        return utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(roomId, ExpInterviewUtterance.LIVE);
    }

    private static String line(int seq, String speaker, String method, String raw, String refined) {
        return "{\"seq\":" + seq + ",\"speaker\":\"" + speaker + "\",\"speakerMethod\":\"" + method + "\",\"rawText\":\"" + raw
                + "\",\"refinedText\":\"" + refined + "\",\"startMs\":" + (seq * 1000) + ",\"endMs\":" + (seq * 1000 + 500) + ",\"matchedQuestionId\":null}";
    }

    private static String utterance(int seq, String matched) {
        return "{\"seq\":" + seq + ",\"speaker\":\"INTERVIEWER\",\"speakerMethod\":\"RULE\",\"rawText\":\"질문\",\"refinedText\":\"질문.\","
                + "\"startMs\":" + (seq * 1000) + ",\"endMs\":" + (seq * 1000 + 500) + ",\"matchedQuestionId\":\"" + matched + "\"}";
    }

    private interface Call {
        Result call(int i) throws Exception;
    }

    /** 같은 요청을 n 번 한꺼번에 보낸다. */
    private static List<Result> together(int n, final Call call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            List<Future<Result>> futures = new ArrayList<Future<Result>>();
            for (int i = 0; i < n; i++) {
                final int k = i;
                futures.add(pool.submit(new Callable<Result>() {
                    @Override
                    public Result call() throws Exception {
                        return call.call(k);
                    }
                }));
            }
            List<Result> out = new ArrayList<Result>();
            for (Future<Result> f : futures) {
                out.add(f.get());
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }
}
