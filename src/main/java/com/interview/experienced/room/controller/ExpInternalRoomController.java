package com.interview.experienced.room.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.experienced.room.dto.ExpRoomDtos;
import com.interview.experienced.room.service.ExpRoomCallbacks;

/** Agent → 백엔드 콜백(API 명세 5장. 방 ID 는 `ERM…`). 인증은 X-Internal-Key(internal.InternalKeyFilter). */
@RestController
@RequestMapping("/internal/v1/rooms/{roomId}")
public class ExpInternalRoomController {

    private final ExpRoomCallbacks callbacks;

    public ExpInternalRoomController(ExpRoomCallbacks callbacks) {
        this.callbacks = callbacks;
    }

    @GetMapping("/context")
    public ObjectNode context(@PathVariable String roomId) {
        return callbacks.context(roomId);
    }

    /** 확정 전사 저장(묶음). (방, 순번)이 같으면 덮어쓴다. */
    @PostMapping("/utterances")
    public Map<String, Object> utterances(@PathVariable String roomId, @Valid @RequestBody ExpRoomDtos.UtterancesRequest request) {
        return saved(callbacks.saveLive(roomId, request.getItems()));
    }

    @PostMapping("/follow-ups")
    public Map<String, Object> followUps(@PathVariable String roomId, @Valid @RequestBody ExpRoomDtos.FollowUpsRequest request) {
        return saved(callbacks.saveFollowUps(roomId, request.getBasedOnSeq(), request.getItems(), request.getModel()));
    }

    /** 사후 STT 보정 전사 전체. 응답의 jobId 는 다시 만드는 AI 리포트의 면접 키(EIV…)다. */
    @PutMapping("/refined-transcript")
    public Map<String, Object> refinedTranscript(@PathVariable String roomId, @Valid @RequestBody ExpRoomDtos.RefinedTranscriptRequest request) {
        Map<String, Object> body = saved(callbacks.replaceRefined(roomId, request.getSttModel(), request.getItems(), request.getAfterSeq()));
        body.put("jobId", null);
        return body;
    }

    @PostMapping("/events")
    public Map<String, Object> events(@PathVariable String roomId, @Valid @RequestBody ExpRoomDtos.EventRequest request) {
        callbacks.event(roomId, request.getType(), request.getMessage(), request.getData());
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("ok", true);
        return body;
    }

    private static Map<String, Object> saved(int count) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("saved", count);
        return body;
    }
}
