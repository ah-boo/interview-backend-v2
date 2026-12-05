package com.interview.experienced;

import java.util.ArrayList;
import java.util.List;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.json.JsonNodeConverter;
import com.interview.common.json.StringListConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 가져온 경력 지원자 정보 한 종류(종류마다 한 줄): 지원자 기본 · 학력 · 근무경력 · 연구경력 · 어학자격 · 면담/지원활동 · 첨부파일 · 면접 일정.
 * 줄은 JSON 배열로 통째로 둔다. 다시 가져오면 이 줄의 내용이 바뀐다. 블라인드 칸의 값은 여기까지 오지 않는다(무엇을 버렸는지만 남긴다).
 * 지금은 면접 일정의 줄만 담는다(지원자 정보와 첨부파일은 새 구상의 표로 옮겼다. 2026-12-05).
 */
@Entity
@Table(name = "IV_EX_TABLE", uniqueConstraints = @UniqueConstraint(name = "UK_IV_EX_TABLE_KIND", columnNames = "TABLE_KIND"))
@Getter
@Setter
@NoArgsConstructor
public class ExpTable {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivExTableSeq")
    @SequenceGenerator(name = "ivExTableSeq", sequenceName = "IV_EX_TABLE_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    /** 종류(ExpKinds 의 키). */
    @Column(name = "TABLE_KIND", nullable = false, length = 40)
    private String kind;

    /** 줄의 배열. 줄 하나는 { 키: 값 } 이다. */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "ROWS_JSON")
    private JsonNode rows;

    @Column(name = "ROW_COUNT", nullable = false)
    private int rowCount;

    /** 받았지만 저장하지 않은 블라인드 항목의 이름(gender, nationality, military). */
    @Convert(converter = StringListConverter.class)
    @Column(name = "BLINDED_FIELDS", length = 500)
    private List<String> blindedFields = new ArrayList<String>();
}
