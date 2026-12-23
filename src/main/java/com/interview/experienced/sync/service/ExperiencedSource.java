package com.interview.experienced.sync.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.experienced.attachment.service.AttachmentExtractor;

/**
 * 경력 지원자 정보와 면접 일정을 가져오는 곳의 교체 지점. app.experienced.source 로 고른다.
 * - fake: {@link FakeExperiencedSource}(지어낸 견본).
 * - view: {@link ViewExperiencedSource}(채용 시스템의 뷰를 읽고, 첨부파일의 원본은 파일 API 로 받는다. 2026-12-09).
 *   뷰 · 칸 · API 의 모양은 지어낸 것이고, 사내에서 설정과 조회 XML 로 맞춘다(`docs/experienced-view.md`).
 *
 * 줄의 키는 고객 DB 구조(docs 의 경력 스키마)의 칸 이름(snake_case)이다. 면접 일정(exp_interview)은 받은 구조에 없어
 * 정해 둔 모양을 쓴다: { interview_id, applicant_id, interview_type, interview_date(YYYY-MM-DD), start_time(HH:mm), end_time, room_name,
 * interviewers[{ employee_no, name, dept_name, knox_id }] }.
 * 블라인드 칸(성별 · 국적 · 병역)은 구현이 주더라도 가져오는 쪽이 저장하기 전에 버린다.
 */
public interface ExperiencedSource {

    /**
     * 지원자 정보: 종류(ExpKinds 의 키. 지원자 기본 ~ 지원동기와 첨부파일 목록) → 줄. 없는 종류는 빈 목록으로 본다. 면접 일정은 싣지 않는다.
     * since: 기준일(수정일이 있으면 수정일, 없으면 등록일. 지원자 줄의 `source_updated_at`)이 이때이거나 그 뒤인 지원자만 준다(2026-12-17).
     * 그 지원자의 학력 · 경력 · 첨부파일 목록 등은 모두 준다. 새 지원자인지 · 수정됐는지는 받는 쪽({@link ExpImporter})이 우리 쪽과 견주어 가른다.
     */
    Map<String, List<ObjectNode>> fetchApplicants(LocalDateTime since);

    /**
     * 면접 일정(면접 하나에 한 줄. 면접위원은 `interviewers`). 지원자 정보와 따로 받는다(2026-12-17).
     * from: 면접일이 이 날이거나 그 뒤인 일정만 준다(받는 날. 지난 일정은 읽지 않는다).
     */
    List<ObjectNode> fetchInterviews(LocalDate from);

    /**
     * 첨부파일 하나의 원본. fileKey: 첨부파일 목록의 원본 파일 키(file_key). 없으면 null. 글자를 뽑는 것은 {@link AttachmentExtractor} 가 한다.
     * (원본 파일은 목록과 따로 하나씩 받기로 정했다. 2026-12-05)
     */
    AttachmentFile openAttachment(String fileKey);

    /** 첨부파일의 원본. bytes 는 원본의 내용(파일 저장소에 둔다)이고, sampleText 는 견본 구현이 "제대로 뽑혔을 때의 글"을 넘기는 자리다(저장소에서 다시 읽은 원본에는 없다). */
    class AttachmentFile {
        private final String fileName;
        private final byte[] bytes;
        private final String sampleText;

        public AttachmentFile(String fileName, byte[] bytes, String sampleText) {
            this.fileName = fileName;
            this.bytes = bytes;
            this.sampleText = sampleText;
        }

        public String getFileName() {
            return fileName;
        }

        public byte[] getBytes() {
            return bytes;
        }

        public String getSampleText() {
            return sampleText;
        }
    }
}
