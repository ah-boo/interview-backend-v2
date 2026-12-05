package com.interview.newgrad;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 에세이. 새 DB 구상의 표 `new_grad_applicant_essay`(`docs/db-v2/20261204/new-grad-db.md` 3.10절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 지원자당 한 줄.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "new_grad_applicant_essay", indexes = @Index(name = "new_grad_applicant_essay_created_at_index", columnList = "recruitment_id, created_at"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantEssay extends NewGradApplicantRow {

    /** RW(뜻 확인 필요) */
    @Column(name = "rw", length = 50)
    private String rw;

    /** 에세이주제1 */
    @Column(name = "essay_topic_1", length = 500)
    private String essayTopic1;

    /** 에세이1 */
    @Lob
    @Column(name = "essay_1")
    private String essay1;

    /** 에세이주제2 */
    @Column(name = "essay_topic_2", length = 500)
    private String essayTopic2;

    /** 에세이2 */
    @Lob
    @Column(name = "essay_2")
    private String essay2;

    /** 에세이주제3 */
    @Column(name = "essay_topic_3", length = 500)
    private String essayTopic3;

    /** 에세이3 */
    @Lob
    @Column(name = "essay_3")
    private String essay3;

    /** 에세이주제4 */
    @Column(name = "essay_topic_4", length = 500)
    private String essayTopic4;

    /** 에세이4 */
    @Lob
    @Column(name = "essay_4")
    private String essay4;
}
