package com.interview.experienced.room.controller;

import java.util.Collections;
import java.util.Map;

import javax.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interview.agent.dto.AgentLookupDtos;
import com.interview.experienced.room.dto.ExpRoomDtos;
import com.interview.experienced.room.service.ExpRoomCallbacks;
import com.interview.experienced.room.service.ExpRoomLookup;
import com.interview.experienced.room.service.ExpRoomService;

import lombok.RequiredArgsConstructor;

/** Agent 가 경력 면접 하나에 대해 읽고 저장하는 것(API 명세 18.6. 면접 키는 `EIV…`). 인증은 internal.InternalKeyFilter. */
@RestController
@RequestMapping("/internal/v1/interviews/{interviewId}")
@RequiredArgsConstructor
public class ExpInternalRoomController {

    private final ExpRoomLookup lookup;
    private final ExpRoomCallbacks callbacks;
    private final ExpRoomService rooms;

    @GetMapping("/live-context")
    public AgentLookupDtos.LiveContext liveContext(@PathVariable String interviewId) {
        return lookup.liveContext(interviewId);
    }

    @GetMapping("/report-context")
    public AgentLookupDtos.ReportContext reportContext(@PathVariable String interviewId) {
        return lookup.reportContext(interviewId);
    }

    @PostMapping("/ticket/verify")
    public AgentLookupDtos.TicketInfo verifyTicket(@PathVariable String interviewId, @RequestBody ExpRoomDtos.TicketRequest request) {
        return rooms.verifyTicket(interviewId, request.getTicket());
    }

    /** 확정된 말 한 줄. 순번이 같으면 덮어쓴다(화자를 고치면 같은 순번으로 다시 온다). */
    @PostMapping("/utterances")
    public Map<String, Integer> utterance(@PathVariable String interviewId, @Valid @RequestBody ExpRoomDtos.UtteranceInput request) {
        return Collections.singletonMap("saved", callbacks.saveLive(interviewId, request) ? 1 : 0);
    }

    @PostMapping("/follow-ups")
    public Map<String, Integer> followUps(@PathVariable String interviewId, @Valid @RequestBody ExpRoomDtos.FollowUpsRequest request) {
        return Collections.singletonMap("saved", callbacks.saveFollowUps(interviewId, request.getBasedOnSeq(), request.getItems()));
    }
}
