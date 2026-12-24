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

        // Agent 가 같은 추천(clientId)을 다시 보내면 새로 저장하지 않는다(같은 묶음 안에서도)
        String once = "{\"basedOnSeq\":0,\"model\":\"fake-fast\",\"items\":[{\"clientId\":\"w-1\",\"text\":\"맡은 역할은 무엇이었나요?\",\"origin\":\"ANSWER\"},"
                + "{\"clientId\":\"w-1\",\"text\":\"맡은 역할은 무엇이었나요?\",\"origin\":\"ANSWER\"}]}";
        assertThat(internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/follow-ups", once).expect(200).json.get("saved").asInt()).isEqualTo(1);
        assertThat(internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/follow-ups", once).expect(200).json.get("saved").asInt()).isZero();
        assertThat(recommendationRepository.findByInterviewSessionIdOrderByIdAsc(roomId)).hasSize(1);
        final String recId = recommendationRepository.findByInterviewSessionIdOrderByIdAsc(roomId).get(0).getId();
        // 추천에 모델 이름(Agent 가 보낸 model)과 지시문 판을 남긴다(12/14 설계 공통 규칙 B4. 2026-12-15)
        assertThat(recommendationRepository.findByInterviewSessionIdOrderByIdAsc(roomId).get(0).getAiModelName()).isEqualTo("fake-fast");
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

        // 방 정보(2026-12-24): 숨겨 둔 예상 꼬리 질문은 그 준비된 질문의 followUps 로, 확인할 점과 저장된 실시간 전사의 끝도 함께 싣는다
        api(HttpMethod.POST, first, "/api/v1/rooms/" + roomId + "/ticket", "{\"audio\":true}").expect(200); // 첫째가 메인 면접위원
        JsonNode context = internal(HttpMethod.GET, "/internal/v1/rooms/" + roomId + "/context", null).expect(200).json;
        assertThat(context.get("lastSeq").asInt()).isZero();
        assertThat(context.get("lastEndMs").asLong()).isZero();
        assertThat(context.get("checkPoints").isArray()).isTrue();
        JsonNode parent = null;
        for (JsonNode q : context.get("questions")) {
            assertThat(q.get("followUps").isArray()).isTrue();
            parent = parent == null && q.get("followUps").size() > 0 ? q : parent;
        }
        assertThat(parent).as("예상 꼬리 질문이 딸린 준비된 질문").isNotNull();
        final String expectedId = parent.get("followUps").get(0).get("id").asText();
        assertThat(context.get("questions").toString()).doesNotContain("\"id\":\"" + expectedId + "\",\"source\"");

        // 미리 만든 추천: 글이 달라도 Agent 가 보낸 질문 ID 로 찾는다. 모르는 ID 이고 글도 다르면 ANSWER 로 남긴다
        String preparedItems = "{\"basedOnSeq\":0,\"items\":[{\"clientId\":\"p-" + expectedId + "\",\"text\":\"다른 말투로 적은 글\",\"rationale\":\"\","
                + "\"origin\":\"PREPARED\",\"preparedQuestionId\":\"" + expectedId + "\"},{\"clientId\":\"p-none\",\"text\":\"목록에 없는 질문\","
                + "\"origin\":\"PREPARED\",\"preparedQuestionId\":\"EQI2099010199999999\"}]}";
        assertThat(internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/follow-ups", preparedItems).expect(200).json.get("saved").asInt()).isEqualTo(2);
        String preparedRec = null;
        for (JsonNode f : apiGet(first, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items")) {
            if (("p-" + expectedId).equals(f.get("clientId").asText())) {
                preparedRec = f.get("id").asText();
                assertThat(f.get("origin").asText()).isEqualTo("PREPARED");
                assertThat(f.get("preparedQuestionId").asText()).isEqualTo(expectedId);
            } else {
                assertThat(f.get("origin").asText()).isEqualTo("ANSWER");
                assertThat(f.get("preparedQuestionId").isNull()).isTrue();
            }
        }
        assertThat(preparedRec).isNotNull();
        for (com.interview.experienced.room.entity.ExpFollowUpRecommendation r : recommendationRepository.findByInterviewSessionIdOrderByIdAsc(roomId)) {
            if (r.getId().equals(preparedRec)) {
                assertThat(r.getQuestionId()).as("그 예상 꼬리 질문의 부모 질문").isEqualTo(parent.get("id").asText());
                assertThat(r.getPromptVersion()).isNull();
            }
        }
        // 메인 면접위원이 채택하면 보이는 질문이 되어 followUps 에서 빠지고 questions 로 온다
        assertThat(api(HttpMethod.POST, first, "/api/v1/follow-ups/" + preparedRec + "/use", null).expect(200).json.get("id").asText()).isEqualTo(expectedId);
        JsonNode after = internal(HttpMethod.GET, "/internal/v1/rooms/" + roomId + "/context", null).expect(200).json;
        assertThat(after.get("questions").toString()).contains("\"id\":\"" + expectedId + "\",\"source\"");
        for (JsonNode q : after.get("questions")) {
            assertThat(q.path("followUps").toString()).doesNotContain(expectedId);
        }

        // 받아 적은 말의 question_id: 준비된 질문은 남기고, 채택한 추천(EFR) · 모르는 ID 는 비운다
        String utterances = "{\"items\":[" + utterance(1, qid) + "," + utterance(2, recId) + "," + utterance(3, "EQI2099010199999999") + "]}";
        internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/utterances", utterances).expect(200);
        List<String> stored = new ArrayList<String>();
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(roomId,
                ExpInterviewUtterance.LIVE)) {
            stored.add(u.getQuestionId());
        }
        assertThat(stored).containsExactly(qid, null, null);

        // 표가 받지 않는 값이 와도 묶음 전체를 잃지 않는다(설계의 CHECK · raw_text 는 비지 않는다):
        // 모르는 화자는 UNKNOWN, 모르는 판정 방법 · NONE 은 비우고, 말이 빈 줄은 저장하지 않으며, 원문이 비고 보정 글만 있으면 그 글을 원문으로 둔다
        String odd = "{\"items\":[" + line(4, "HOST", "MAGIC", "모르는 값의 말", "모르는 값의 말.") + "," + line(5, "CANDIDATE", "LLM", "", "") + ","
                + line(6, "CANDIDATE", "NONE", "   ", "보정 글만") + "," + line(7, "", "LLM", "화자 없는 말", "") + "]}";
        assertThat(internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/utterances", odd).expect(200).json.get("saved").asInt()).isEqualTo(3);
        List<String> lines = new ArrayList<String>();
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(roomId,
                ExpInterviewUtterance.LIVE)) {
            if (u.getSequenceNumber().intValue() >= 4) {
                lines.add(u.getSequenceNumber() + "|" + u.getSpeaker() + "|" + u.getSpeakerMethod() + "|" + u.getRawText());
            }
        }
        assertThat(lines).containsExactly("4|UNKNOWN|null|모르는 값의 말", "6|CANDIDATE|null|보정 글만", "7|UNKNOWN|LLM|화자 없는 말");
        JsonNode resumed = internal(HttpMethod.GET, "/internal/v1/rooms/" + roomId + "/context", null).expect(200).json;
        assertThat(resumed.get("lastSeq").asInt()).isEqualTo(7);
        assertThat(resumed.get("lastEndMs").asLong()).isEqualTo(7500L);

        // 보정 전사도 같다: 말이 빈 줄만 빠진다
        String refined = "{\"sttModel\":\"fake-stt\",\"items\":[" + line(1, "INTERVIEWER", "CHANNEL", "보정한 말", "보정한 말.") + ","
                + line(2, "NARRATOR", "GUESS", "", "") + "]}";
        assertThat(internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript", refined).expect(200).json.get("saved").asInt())
                .isEqualTo(1);
        List<ExpInterviewUtterance> post = utteranceRepository
                .findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(roomId, ExpInterviewUtterance.POST);
        assertThat(post).hasSize(1);
        assertThat(post.get(0).getSpeakerMethod()).isEqualTo("CHANNEL");

        // 말이 하나도 없는 보정 전사(칸 이름이 다르게 온 것도 같다)는 거절하고 있던 것을 그대로 둔다(2026-12-24)
        for (String bad : new String[] { line(1, "CANDIDATE", "LLM", "", " "), "{\"seq\":1,\"text\":\"다른 칸 이름\"}" }) {
            internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript", "{\"items\":[" + bad + "]}").expect(400);
        }
        assertThat(utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(roomId,
                ExpInterviewUtterance.POST)).hasSize(1);

        // 유니크가 없어도(2026-12-17) 겹쳐 들어온 것이 두 줄이 되지 않는다: 통째로 바꾸기 넷을 한꺼번에, 한 묶음 안의 같은 순번
        final String again = "{\"sttModel\":\"fake-stt\",\"items\":[" + line(1, "INTERVIEWER", "CHANNEL", "다시 보정", "다시 보정.") + ","
                + line(2, "CANDIDATE", "CHANNEL", "둘째 말", "둘째 말.") + "," + line(2, "CANDIDATE", "CHANNEL", "겹친 순번", "겹친 순번.") + "]}";
        for (Result r : together(4, new Call() {
            @Override
            public Result call(int i) throws Exception {
                return internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript", again);
            }
        })) {
            assertThat(r.expect(200).json.get("saved").asInt()).isEqualTo(2);
        }
        List<Integer> seqs = new ArrayList<Integer>();
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(roomId,
                ExpInterviewUtterance.POST)) {
            seqs.add(u.getSequenceNumber());
        }
        assertThat(seqs).containsExactly(1, 2);

        // 면접 도중 Agent 가 다시 켜졌을 때(2026-12-24): afterSeq 까지는 받아 적은 말을 그대로 옮겨 적고 그 뒤에 붙인다. 다시 와도 결과가 같다
        String tail = "{\"sttModel\":\"fake-stt\",\"afterSeq\":6,\"items\":[" + line(7, "CANDIDATE", "CHANNEL", "뒤의 말", "뒤의 말.") + ","
                + line(8, "CANDIDATE", "CHANNEL", "끝 말", "끝 말.") + "]}";
        for (int i = 0; i < 2; i++) {
            assertThat(internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript", tail).expect(200).json.get("saved").asInt())
                    .isEqualTo(7);
        }
        List<String> kept = new ArrayList<String>();
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(roomId,
                ExpInterviewUtterance.POST)) {
            kept.add(u.getSequenceNumber() + "|" + u.getRawText());
        }
        assertThat(kept).containsExactly("1|질문", "2|질문", "3|질문", "4|모르는 값의 말", "6|보정 글만", "7|뒤의 말", "8|끝 말");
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
