package com.interview.agent;

import lombok.Getter;

/** Agent 호출 실패. code 는 API 명세의 AGENT_UNAVAILABLE(연결·시간 초과) 또는 MODEL_FAILED(Agent 가 오류 응답). */
@Getter
public class AgentException extends RuntimeException {

    public static final String AGENT_UNAVAILABLE = "AGENT_UNAVAILABLE";
    public static final String MODEL_FAILED = "MODEL_FAILED";

    /** 면접 음성이 없음 · 음성에 말이 없음: 다시 해도 같으므로 다시 시도하지 않는다(API 명세 18.6). */
    public static final String AUDIO_NOT_FOUND = "AUDIO_NOT_FOUND";
    public static final String EMPTY_TRANSCRIPT = "EMPTY_TRANSCRIPT";

    private final String code;

    public AgentException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }
}
