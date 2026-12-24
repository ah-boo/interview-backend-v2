package com.interview.agent;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.FollowUpTestDtos;
import com.interview.auth.service.AppSecurityProperties;
import com.interview.internal.InternalKeyFilter;

/** Agent 를 HTTP 로 부르는 구현(API 명세 4장). 제한 시간별로 RestTemplate 을 하나씩 만들어 재사용한다. */
@Component
@ConditionalOnProperty(name = "app.agent.mode", havingValue = "http", matchIfMissing = true)
public class HttpAgentClient implements AgentClient {

    private static final Logger log = LoggerFactory.getLogger(HttpAgentClient.class);
    private static final long HEALTH_CACHE_MILLIS = 5000L;

    private final AgentProperties props;
    private final String internalKey;
    private final ObjectMapper objectMapper;
    private final Map<Integer, RestTemplate> templates = new ConcurrentHashMap<Integer, RestTemplate>();

    private final Object healthLock = new Object();
    private volatile long healthCheckedAt;
    private volatile AgentDtos.Health lastHealth = new AgentDtos.Health("DOWN", null, null);

    /** 꼬리 질문 테스트의 제한 시간(초). 화면에서 기다리는 호출이라 짧게 둔다. 설정의 주인은 agentconfig/service/AgentConfigProperties 다. */
    @Value("${app.agent-config.follow-up-test-timeout-seconds:30}")
    private int followUpTestTimeoutSeconds = 30;

    public HttpAgentClient(AgentProperties props, AppSecurityProperties securityProps, ObjectMapper objectMapper) {
        this.props = props;
        this.internalKey = securityProps.getInternalKey();
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean isUp() {
        return health().isUp();
    }

    /**
     * 결과를 5초 동안 기억한다(화면이 자주 물어도 Agent 를 그만큼 부르지 않게). 5초는 호출이 끝난 시각부터 센다.
     * 기억한 값이 낡은 순간에 요청이 몰려도 한 요청만 Agent 를 부르고, 나머지는 그 결과를 기다렸다가 같이 쓴다.
     */
    @Override
    public AgentDtos.Health health() {
        if (System.currentTimeMillis() - healthCheckedAt < HEALTH_CACHE_MILLIS) {
            return lastHealth;
        }
        synchronized (healthLock) {
            if (System.currentTimeMillis() - healthCheckedAt < HEALTH_CACHE_MILLIS) {
                return lastHealth;
            }
            AgentDtos.Health result;
            try {
                JsonNode body = template(props.getHealthTimeoutSeconds()).getForObject(props.getBaseUrl() + "/health",
                        JsonNode.class);
                boolean up = body != null && "UP".equalsIgnoreCase(body.path("status").asText());
                result = new AgentDtos.Health(up ? "UP" : "DOWN", textOrNull(body, "llmStatus"),
                        textOrNull(body, "sttStatus"));
                if (up && body.path("models").isArray()) {
                    for (JsonNode m : body.path("models")) {
                        result.getModels().add(new AgentDtos.HealthModel(m.path("role").asText(""),
                                m.path("impl").asText(""), m.path("model").asText("")));
                    }
                }
            } catch (RestClientException e) {
                result = new AgentDtos.Health("DOWN", null, null);
            }
            lastHealth = result;
            healthCheckedAt = System.currentTimeMillis();
            return result;
        }
    }

    private static String textOrNull(JsonNode body, String field) {
        return body == null || !body.hasNonNull(field) ? null : body.get(field).asText();
    }

    @Override
    public AgentDtos.BriefingResponse createBriefing(AgentDtos.BriefingRequest request) {
        AgentDtos.BriefingResponse response = post("/internal/v1/briefings", request, AgentDtos.BriefingResponse.class,
                props.timeouts(request.getTrack()).getBriefingSeconds());
        List<String> parts = request.getParts() == null ? Collections.<String>emptyList() : request.getParts();
        if (parts.contains("SUMMARY") && !hasText(response.getSummary(), "headline", "keyPoints", "strengths", "checkPoints", "timeline")) {
            throw new AgentException(AgentException.MODEL_FAILED, "AI가 보낸 사전 리포트에 내용이 없습니다.", null);
        }
        if (parts.contains("KIND_SUMMARY") && !hasKnownTypes(request, response.getKindSummary())) {
            throw new AgentException(AgentException.MODEL_FAILED, "AI가 보낸 면접 종류별 요약에 맞는 질문 유형이 없습니다.", null);
        }
        return response;
    }

    /**
     * 받은 내용에 아는 칸의 글이 하나라도 있는가. 모르는 칸은 읽을 때 버리므로, 칸 이름이 다르게 오면 오류 없이 빈 내용이 된다.
     * 그대로 저장하면 있던 결과를 빈 것이 밀어내므로 실패로 본다(2026-12-24).
     */
    private static boolean hasText(JsonNode content, String... fields) {
        for (String field : fields) {
            if (content != null && anyText(content.path(field))) {
                return true;
            }
        }
        return false;
    }

    private static boolean anyText(JsonNode node) {
        if (node.isTextual()) {
            return !node.asText().trim().isEmpty();
        }
        for (JsonNode child : node) {
            if (anyText(child)) {
                return true;
            }
        }
        return false;
    }

    /** 요약의 칸 가운데 보낸 질문 유형과 이름이 맞는 것이 있는가. 칸이 하나도 없는 것(적을 사실이 없음)은 정상이다. */
    private static boolean hasKnownTypes(AgentDtos.BriefingRequest request, JsonNode kindSummary) {
        JsonNode items = kindSummary == null ? null : kindSummary.get("items");
        if (items == null || !items.isArray()) {
            return false;
        }
        Set<String> names = new HashSet<String>();
        if (request.getQuestionSetting() != null) {
            for (AgentDtos.QuestionTypePart type : request.getQuestionSetting().getTypes()) {
                names.add(type.getName() == null ? "" : type.getName().trim());
            }
        }
        for (JsonNode item : items) {
            if (names.contains(item.path("questionTypeName").asText("").trim()) && anyText(item.path("summary"))) {
                return true;
            }
        }
        return items.size() == 0;
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PreReportResponse newGradPreReport(
            com.interview.agent.dto.NewGradAgentDtos.PreReportRequest request) {
        return post("/new_grad/pre_report", request, com.interview.agent.dto.NewGradAgentDtos.PreReportResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.NEW_GRAD).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse newGradPreQuestions(
            com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request) {
        return post("/new_grad/pre_questions", request, com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.NEW_GRAD).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse newGradRegenerateQuestion(
            com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        return post("/new_grad/regenerate_question", request, com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.NEW_GRAD).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse newGradRegenerateFollowUp(
            com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        return post("/new_grad/regenerate_follow_up", request, com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.NEW_GRAD).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse newGradPersonaQuestions(
            com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        return post("/new_grad/persona_questions", request, com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.NEW_GRAD).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.Report experiencedPreReport(
            com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request) {
        return post("/experienced/pre_report", request, com.interview.agent.dto.NewGradAgentDtos.Report.class,
                props.timeouts(com.interview.agentconfig.dto.Track.EXPERIENCED).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse experiencedPreQuestions(
            com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request) {
        return post("/experienced/pre_questions", request, com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.EXPERIENCED).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse experiencedRegenerateQuestion(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        return post("/experienced/regenerate_question", request, com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.EXPERIENCED).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse experiencedRegenerateFollowUp(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        return post("/experienced/regenerate_follow_up", request, com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.EXPERIENCED).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse experiencedPersonaQuestions(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        return post("/experienced/persona_questions", request, com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse.class,
                props.timeouts(com.interview.agentconfig.dto.Track.EXPERIENCED).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.FollowUpRedoDtos.Response regenerateFollowUps(com.interview.agent.dto.FollowUpRedoDtos.Request request) {
        // 사전 리포트의 예상 꼬리질문과 같은 모델을 한 번 부른다. 제한 시간은 질문 만들기와 같게 둔다
        return post("/internal/v1/briefings/follow-ups", request, com.interview.agent.dto.FollowUpRedoDtos.Response.class,
                props.timeouts(request.getTrack()).getBriefingSeconds());
    }

    @Override
    public com.interview.agent.dto.RestyleDtos.Response restyle(com.interview.agent.dto.RestyleDtos.Request request) {
        // 짧은 일이지만 질문 수만큼 글을 쓰므로 제한 시간은 질문 만들기와 같게 둔다
        return post("/internal/v1/briefings/restyle", request, com.interview.agent.dto.RestyleDtos.Response.class,
                props.timeouts(request.getTrack()).getBriefingSeconds());
    }

    @Override
    public AgentDtos.EvaluationResponse evaluate(AgentDtos.EvaluationRequest request) {
        return post("/internal/v1/evaluations", request, AgentDtos.EvaluationResponse.class,
                props.timeouts(request.getTrack()).getEvaluationSeconds());
    }

    @Override
    public AgentDtos.ReportResponse createReport(AgentDtos.ReportRequest request) {
        AgentDtos.ReportResponse response = post("/internal/v1/reports", request, AgentDtos.ReportResponse.class,
                props.timeouts(request.getTrack()).getReportSeconds());
        if (!hasText(response.getContent(), "headline", "overallComment", "competencies")) {
            throw new AgentException(AgentException.MODEL_FAILED, "AI가 보낸 면접 리포트에 내용이 없습니다.", null);
        }
        return response;
    }

    @Override
    public AgentDtos.FinalizeResponse finalizeRoom(String roomId, boolean postStt) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("postStt", postStt);
        return post("/internal/v1/rooms/" + roomId + "/finalize", body, AgentDtos.FinalizeResponse.class,
                props.getFinalizeTimeoutSeconds());
    }

    @Override
    public AgentDtos.StatsResponse stats() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(InternalKeyFilter.HEADER, internalKey);
        try {
            AgentDtos.StatsResponse result = template(props.getStatsTimeoutSeconds())
                    .exchange(props.getBaseUrl() + "/internal/v1/stats", HttpMethod.GET, new HttpEntity<Object>(headers),
                            AgentDtos.StatsResponse.class)
                    .getBody();
            if (result == null) {
                throw new AgentException(AgentException.AGENT_UNAVAILABLE, "Agent 통계 응답이 비어 있습니다.", null);
            }
            return result;
        } catch (RestClientException e) {
            throw new AgentException(AgentException.AGENT_UNAVAILABLE, "Agent 통계를 읽을 수 없습니다.", e);
        }
    }

    @Override
    public FollowUpTestDtos.Response followUpTest(FollowUpTestDtos.Request request) {
        return post("/internal/v1/follow-ups/test", request, FollowUpTestDtos.Response.class, followUpTestTimeoutSeconds);
    }

    private <T> T post(String path, Object body, Class<T> responseType, int readTimeoutSeconds) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(InternalKeyFilter.HEADER, internalKey);
        // 새 Agent 의 경로(18장)는 X-API-Key 로 받는다. 값은 같다
        headers.set(InternalKeyFilter.API_KEY_HEADER, internalKey);
        try {
            T result = template(readTimeoutSeconds)
                    .exchange(props.getBaseUrl() + path, HttpMethod.POST, new HttpEntity<Object>(body, headers), responseType)
                    .getBody();
            if (result == null) {
                throw new AgentException(AgentException.MODEL_FAILED, "Agent 응답이 비어 있습니다: " + path, null);
            }
            return result;
        } catch (HttpStatusCodeException e) {
            // Agent 가 오류 응답을 줌. 본문이 API 명세의 오류 모양이면 code/message 를 그대로 쓴다.
            String code = AgentException.MODEL_FAILED;
            String message = "Agent 오류 응답(" + e.getRawStatusCode() + "): " + path;
            try {
                JsonNode error = objectMapper.readTree(e.getResponseBodyAsString());
                if (error.hasNonNull("code")) {
                    code = error.get("code").asText();
                }
                if (error.hasNonNull("message")) {
                    message = error.get("message").asText();
                }
            } catch (Exception ignore) {
                // 본문이 JSON 이 아니면 기본 메시지를 쓴다.
            }
            throw new AgentException(code, message, e);
        } catch (RestClientException e) {
            // 연결 실패, 시간 초과, 응답 해석 실패
            log.debug("Agent 호출 실패 {}", path, e);
            throw new AgentException(AgentException.AGENT_UNAVAILABLE, "Agent 를 호출할 수 없습니다: " + path, e);
        }
    }

    private RestTemplate template(final int readTimeoutSeconds) {
        RestTemplate template = templates.get(readTimeoutSeconds);
        if (template == null) {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(props.getConnectTimeoutSeconds() * 1000);
            factory.setReadTimeout(readTimeoutSeconds * 1000);
            template = new RestTemplate(factory);
            template.setMessageConverters(Collections.<HttpMessageConverter<?>>singletonList(
                    new MappingJackson2HttpMessageConverter(objectMapper)));
            templates.put(readTimeoutSeconds, template);
        }
        return template;
    }
}
