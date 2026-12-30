package com.interview.agent;

import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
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

    /** 리포트 작업이 끝났는지 묻는 간격(밀리초). 작업 조회 하나의 제한 시간은 10초다. */
    long reportPollMillis = 5000L;
    private static final int REPORT_POLL_TIMEOUT_SECONDS = 10;
    /** 작업 조회가 잠깐 안 되는 것은 이만큼까지 넘긴다(그 사이에도 Agent 는 만들고 있다). */
    private static final int REPORT_POLL_FAILURES = 5;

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
                // Agent 의 /health 는 status "ok" 와, LLM · 음성 인식의 주소를 넣었는가를 준다(실제로 불러 보지는 않는다)
                boolean up = body != null && ("ok".equalsIgnoreCase(body.path("status").asText())
                        || "UP".equalsIgnoreCase(body.path("status").asText()));
                result = new AgentDtos.Health(up ? "UP" : "DOWN", configured(body, "llmConfigured"), configured(body, "sttConfigured"));
            } catch (RestClientException e) {
                result = new AgentDtos.Health("DOWN", null, null);
            }
            lastHealth = result;
            healthCheckedAt = System.currentTimeMillis();
            return result;
        }
    }

    private static String configured(JsonNode body, String field) {
        return body == null || !body.path(field).isBoolean() ? null : body.path(field).asBoolean() ? "OK" : "DOWN";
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
        com.interview.agent.dto.NewGradAgentDtos.Report report = post("/experienced/pre_report", request,
                com.interview.agent.dto.NewGradAgentDtos.Report.class,
                props.timeouts(com.interview.agentconfig.dto.Track.EXPERIENCED).getBriefingSeconds());
        // 핵심 이력이 없는 답은 실패다(18.5: Agent 도 없으면 502 EMPTY_RESULT). 그대로 저장하면 있던 리포트를 빈 것이 밀어낸다
        if (report == null || report.getKeyCareers() == null || report.getKeyCareers().isEmpty()) {
            throw new AgentException(AgentException.MODEL_FAILED, "AI가 보낸 사전 리포트에 내용이 없습니다.", null);
        }
        return report;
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

    /** 작업으로 접수하고(202) 끝날 때까지 물어본다. Agent 가 다시 켜지면 작업이 사라져 404 다: 실패로 치고 부르는 쪽이 다시 시도한다. */
    @Override
    public AgentDtos.EvaluationReport createReport(String interviewId) {
        String path = "/experienced/evaluation_report";
        AgentDtos.ReportJob job = post(path, Collections.singletonMap("interview_id", interviewId), AgentDtos.ReportJob.class,
                props.timeouts(com.interview.agentconfig.dto.Track.EXPERIENCED).getBriefingSeconds());
        String jobPath = path + "/jobs/" + job.getJobId();
        int limit = props.timeouts(com.interview.agentconfig.dto.Track.EXPERIENCED).getReportSeconds();
        long deadline = System.nanoTime() + limit * 1000000000L;
        int failures = 0;
        while (!"SUCCEEDED".equals(job.getStatus()) && !"FAILED".equals(job.getStatus())) {
            if (System.nanoTime() > deadline) {
                throw new AgentException(AgentException.AGENT_UNAVAILABLE, "AI 리포트를 " + limit + "초 동안 기다렸지만 끝나지 않았습니다.", null);
            }
            try {
                Thread.sleep(reportPollMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AgentException(AgentException.AGENT_UNAVAILABLE, "AI 리포트를 기다리다 멈췄습니다.", e);
            }
            try {
                job = call(HttpMethod.GET, jobPath, null, AgentDtos.ReportJob.class, REPORT_POLL_TIMEOUT_SECONDS);
                failures = 0;
            } catch (AgentException e) {
                if (e.getCause() instanceof HttpStatusCodeException
                        && ((HttpStatusCodeException) e.getCause()).getStatusCode() == HttpStatus.NOT_FOUND) {
                    throw new AgentException(AgentException.AGENT_UNAVAILABLE, "만들던 AI 리포트 작업이 Agent 에 없습니다(Agent 가 다시 켜졌습니다).", e);
                }
                if (!AgentException.AGENT_UNAVAILABLE.equals(e.getCode()) || ++failures >= REPORT_POLL_FAILURES) {
                    throw e;
                }
            }
        }
        if ("FAILED".equals(job.getStatus())) {
            throw new AgentException(job.getErrorCode() == null ? AgentException.MODEL_FAILED : job.getErrorCode(),
                    job.getErrorMessage() == null || job.getErrorMessage().isEmpty() ? "AI가 면접 리포트를 만들지 못했습니다." : job.getErrorMessage(), null);
        }
        // 항목이 하나도 없는 답은 실패다. 그대로 저장하면 빈 리포트가 메일로 나간다
        if (job.getResult() == null || job.getResult().getSections() == null || job.getResult().getSections().isEmpty()) {
            throw new AgentException(AgentException.MODEL_FAILED, "AI가 보낸 면접 리포트에 내용이 없습니다.", null);
        }
        return job.getResult();
    }

    private <T> T post(String path, Object body, Class<T> responseType, int readTimeoutSeconds) {
        return call(HttpMethod.POST, path, body, responseType, readTimeoutSeconds);
    }

    private <T> T call(HttpMethod method, String path, Object body, Class<T> responseType, int readTimeoutSeconds) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(InternalKeyFilter.API_KEY_HEADER, internalKey);
        try {
            T result = template(readTimeoutSeconds)
                    .exchange(props.getBaseUrl() + path, method, new HttpEntity<Object>(body, headers), responseType)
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
            if (e.getCause() instanceof SocketTimeoutException && String.valueOf(e.getCause().getMessage()).startsWith("Read")) {
                throw new AgentException(AgentException.AGENT_UNAVAILABLE,
                        "AI 응답을 " + readTimeoutSeconds + "초 동안 기다렸지만 오지 않았습니다: " + path, e);
            }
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
