package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 지원동기. 새 DB 구상의 표 `experienced_applicant_motivation`(`docs/db-v2/20261204/experienced-db.md` 3.7절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 문항마다 한 줄이고, 순번은 원본에 없어 받은 순서대로 1부터 서버가 붙인다.
 */
@Entity
@Table(name = "experienced_applicant_motivation")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantMotivation extends ExpApplicantSeqRow {

    /** 항목(문항 제목) */
    @Column(name = "item_name", length = 200)
    private String itemName;

    /** 내용(지원자가 쓴 글). 받은 그대로 둔다 */
    @Lob
    @Column(name = "content")
    private String content;
}
