package com.interview.newgrad;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 평가위원조(조 하나에 한 줄). 새 DB 구상의 표 `new_grad_interviewer_group`(`docs/db-v2/20261204/new-grad-schedule-db.md` 3.1절. 2026-12-05).
 * 같은 조 코드라도 인성 A1 과 직무 A1 은 다른 조다. 조의 면접일을 여기에 둔다(조마다 하나). 조에서 지원자를 모두 빼도 조는 남는다.
 * 조의 내용(지원자 · 면접위원 줄)이 바뀔 때마다 수정일을 바꾼다: 화면이 읽은 뒤에 다른 사람이 고쳤는지를 이 값으로 안다.
 */
@Entity
@Table(name = "new_grad_interviewer_group")
@IdClass(NewGradInterviewerGroupKey.class)
@Getter
@Setter
@NoArgsConstructor
public class NewGradInterviewerGroup extends AuditedRow implements Persistable<NewGradInterviewerGroupKey> {

    /** 채용 시즌 → new_grad_recruitment.recruitment_id */
    @Id
    @Column(name = "recruitment_id", length = 20)
    private String recruitmentId;

    /** 면접 종류 코드 PERSONALITY(인성 면접) · JOB(직무 면접). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다. */
    @Id
    @Column(name = "interview_kind_code", length = 30)
    private String interviewKindCode;

    /** 평가위원조 코드. 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다. */
    @Id
    @Column(name = "group_code", length = 30)
    private String groupCode;

    /** 면접일(그날 00:00). 지원자 일정 파일의 면접일자에서 정한다. 면접위원 파일만 들어와 아직 모르면 비어 있다. */
    @Column(name = "interview_at")
    private LocalDateTime interviewAt;

    /** 아직 DB 에 없는 줄인가(서버가 만든 줄). DB 에서 읽은 줄은 false. 키를 서버가 정하므로 저장할 때 먼저 읽어 보지 않게 한다. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradInterviewerGroupKey getId() {
        return new NewGradInterviewerGroupKey(recruitmentId, interviewKindCode, groupCode);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
