package com.interview.experienced;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.common.web.ListResponse;

/** 경력 면접 방 · 질문 · 내 메모(API 명세 17장. 면접 키 `EIV…`, 방 `ERM…`, 질문 `EQI…`/`EFR…`, 추천 `EFR…`). 그 면접의 면접위원만. */
@RestController
@RequestMapping("/api/v1")
public class ExpRoomController {

    private final ExpRoomService service;

    public ExpRoomController(ExpRoomService service) {
        this.service = service;
    }

    @PostMapping("/interviews/{id}/room")
    public ObjectNode open(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return service.open(id, user);
    }

    @GetMapping("/rooms/{id}")
    public ObjectNode get(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return service.get(id, user);
    }

    @PostMapping("/rooms/{id}/start")
    public ObjectNode start(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return service.start(id, user);
    }

    @PostMapping("/rooms/{id}/end")
    public ObjectNode end(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return service.end(id, user);
    }

    @PostMapping("/rooms/{id}/ticket")
    public ObjectNode ticket(@PathVariable String id, @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        boolean audio = body != null && body.path("audio").asBoolean(false);
        return service.ticket(id, audio, user);
    }

    @GetMapping("/rooms/{id}/utterances")
    public ListResponse<ObjectNode> utterances(@PathVariable String id, @RequestParam(required = false) Integer afterSeq,
            @AuthenticationPrincipal CurrentUser user) {
        return ListResponse.of(service.utterances(id, afterSeq, user));
    }

    @GetMapping("/rooms/{id}/follow-ups")
    public ListResponse<ObjectNode> followUps(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return ListResponse.of(service.followUps(id, user));
    }

    @PostMapping("/follow-ups/{id}/use")
    public ObjectNode useFollowUp(@PathVariable String id, @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        JsonNode m = body == null ? null : body.get("method");
        return service.useFollowUp(id, m == null || m.isNull() ? null : m.asText(), user);
    }

    @GetMapping("/interviews/{id}/questions")
    public ListResponse<ObjectNode> questions(@PathVariable String id, @org.springframework.web.bind.annotation.RequestParam(required = false) String personaId,
            @AuthenticationPrincipal CurrentUser user) {
        List<ObjectNode> items = service.questions(id, personaId, user);
        return ListResponse.of(items);
    }

    @PatchMapping("/questions/{id}")
    public ObjectNode patchQuestion(@PathVariable String id, @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return service.patchQuestion(id, body, user);
    }

    @GetMapping("/interviews/{id}/my-memo")
    public ObjectNode memo(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return service.memo(id, user);
    }

    @PutMapping("/interviews/{id}/my-memo")
    public ObjectNode saveMemo(@PathVariable String id, @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return service.saveMemo(id, body, user);
    }
}
