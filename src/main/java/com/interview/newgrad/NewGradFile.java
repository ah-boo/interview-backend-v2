package com.interview.newgrad;

import java.time.LocalDateTime;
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
 * 올린 신입 파일 하나(종류마다 한 줄): 지원자 정보 8종과 면접 일정 2종. 줄은 JSON 배열로 통째로 둔다.
 * 같은 종류를 다시 올리면 이 줄의 내용이 바뀐다. 블라인드 열의 값은 여기까지 오지 않는다(무엇을 버렸는지만 남긴다).
 */
@Entity
@Table(name = "IV_NG_FILE", uniqueConstraints = @UniqueConstraint(name = "UK_IV_NG_FILE_KIND", columnNames = "FILE_KIND"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradFile {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivNgFileSeq")
    @SequenceGenerator(name = "ivNgFileSeq", sequenceName = "IV_NG_FILE_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    /** 종류(NewGradKinds 의 키). */
    @Column(name = "FILE_KIND", nullable = false, length = 40)
    private String kind;

    @Column(name = "FILE_NAME", length = 300)
    private String fileName;

    /** 줄의 배열. 줄 하나는 { 키: 값 } 이다. */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "ROWS_JSON")
    private JsonNode rows;

    @Column(name = "ROW_COUNT", nullable = false)
    private int rowCount;

    @Column(name = "UPLOADED_AT", nullable = false)
    private LocalDateTime uploadedAt;

    @Column(name = "UPLOADED_BY", length = 100)
    private String uploadedBy;

    /** 올린 뒤 화면(면접 일정)에서 고친 횟수. */
    @Column(name = "EDIT_COUNT", nullable = false)
    private int edits;

    @Column(name = "EDITED_AT")
    private LocalDateTime editedAt;

    @Column(name = "EDITED_BY", length = 100)
    private String editedBy;

    /** 다시 올릴 때 면접일이 지나 앞의 내용을 그대로 둔 지원자 수. */
    @Column(name = "KEPT_COUNT", nullable = false)
    private int kept;

    /** 파일에 있었지만 읽지 않은 블라인드 항목의 이름(birthDate, nationality, military, schoolRegion). */
    @Convert(converter = StringListConverter.class)
    @Column(name = "BLINDED_FIELDS", length = 500)
    private List<String> blindedFields = new ArrayList<String>();
}
