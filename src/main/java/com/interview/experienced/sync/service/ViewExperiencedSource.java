package com.interview.experienced.sync.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;

import lombok.RequiredArgsConstructor;

/**
 * 채용 시스템의 뷰를 읽는 구현(app.experienced.source=view. 2026-12-09). 사내에서 바꿀 곳은 `docs/experienced-view.md` 에 있다.
 * - 지원자 정보 일곱 가지 · 첨부파일의 목록 · 면접 일정은 뷰에서 읽는다({@link ExperiencedViewDb}. 우리 DB 와 다른 주소 · 계정).
 *   뷰 이름은 설정(app.experienced.view.names.*), 칸 이름은 조회 XML(`resources/recruit-view/ExperiencedViewQueryMapper.xml`)에서 맞춘다.
 * - 첨부파일의 원본은 파일 키로 하나씩 받는다({@link ExperiencedFileApiClient}).
 * - 블라인드 칸(성별 · 국적 · 병역)은 조회 XML 이 읽지 않는다(혹시 읽어 와도 {@link ExpImporter} 가 저장하기 전에 버린다).
 * 지금 뷰 · 칸 · API 의 모양은 지어낸 것이다. 무엇을 어떻게 저장하는지는 견본({@link FakeExperiencedSource})일 때와 같다.
 */
@Component
@ConditionalOnProperty(prefix = "app.experienced", name = "source", havingValue = "view")
@RequiredArgsConstructor
public class ViewExperiencedSource implements ExperiencedSource {

    private final ExperiencedViewDb db;
    private final ExperiencedFileApiClient files;

    @Override
    public Map<String, List<ObjectNode>> fetchApplicants(final LocalDateTime since) {
        // 연결 하나로 이어서 읽는다. 기준일이 since 이거나 그 뒤인 지원자와 그 지원자의 줄만 읽는다
        return db.read(mapper -> {
            Map<String, List<ObjectNode>> out = new LinkedHashMap<String, List<ObjectNode>>();
            out.put(ExpKinds.APPLICANT, ExperiencedViewDb.rows(mapper.applicants(since)));
            out.put(ExpKinds.EDUCATION, ExperiencedViewDb.rows(mapper.educations(since)));
            out.put(ExpKinds.WORK, ExperiencedViewDb.rows(mapper.workCareers(since)));
            out.put(ExpKinds.RESEARCH, ExperiencedViewDb.rows(mapper.researchCareers(since)));
            out.put(ExpKinds.CERT, ExperiencedViewDb.rows(mapper.languageCerts(since)));
            out.put(ExpKinds.ACTIVITY, ExperiencedViewDb.rows(mapper.activities(since)));
            out.put(ExpKinds.MOTIVATION, ExperiencedViewDb.rows(mapper.motivations(since)));
            out.put(ExpKinds.ATTACHMENT, ExperiencedViewDb.rows(mapper.attachments(since)));
            return out;
        });
    }

    @Override
    public List<ObjectNode> fetchInterviews(final LocalDate from) {
        // 면접 일정을 먼저 읽고, 받은 일정을 하나씩 돌며 그 면접 키로 면접위원을 읽는다(2026-12-17 사용자 결정). 한 연결 안에서 돈다
        return db.read(mapper -> {
            List<ObjectNode> interviews = ExperiencedViewDb.rows(mapper.interviews(from, from.toString()));
            List<ObjectNode> interviewers = new ArrayList<ObjectNode>();
            java.util.Set<String> asked = new java.util.HashSet<String>();
            for (ObjectNode i : interviews) {
                String interviewId = ExpStore.s(i, "interview_id");
                if (!interviewId.isEmpty() && asked.add(interviewId)) {
                    interviewers.addAll(ExperiencedViewDb.rows(mapper.interviewers(interviewId)));
                }
            }
            return withInterviewers(interviews, interviewers);
        });
    }

    /** 면접 일정 줄에 그 면접의 면접위원을 `interviewers` 로 넣는다(면접위원이 없는 면접은 빈 목록). */
    public static List<ObjectNode> withInterviewers(List<ObjectNode> interviews, List<ObjectNode> interviewers) {
        Map<String, ArrayNode> byInterview = new LinkedHashMap<String, ArrayNode>();
        for (ObjectNode v : interviewers) {
            String interviewId = ExpStore.s(v, "interview_id");
            ArrayNode members = byInterview.get(interviewId);
            if (members == null) {
                members = Json.array();
                byInterview.put(interviewId, members);
            }
            ObjectNode member = v.deepCopy();
            member.remove("interview_id");
            members.add(member);
        }
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        for (ObjectNode i : interviews) {
            ArrayNode members = byInterview.get(ExpStore.s(i, "interview_id"));
            i.set("interviewers", members == null ? Json.array() : members);
            out.add(i);
        }
        return out;
    }

    @Override
    public AttachmentFile openAttachment(String fileKey) {
        byte[] bytes = files.download(fileKey);
        // 파일명은 뷰의 목록에서 받은 것을 쓴다(저장할 때 ExpAttachments 가 넣는다). 견본의 글(sampleText)은 없다
        return bytes == null ? null : new AttachmentFile(null, bytes, null);
    }
}
