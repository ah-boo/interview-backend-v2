package com.interview.code;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import com.interview.agentconfig.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 코드 그룹(API 명세 16장). 그룹 하나가 값 목록 하나다. 새 DB 구상의 표 `common_code_group`(`docs/db-v2/20261204/system-db.md` 3.4).
 * 번호 칸이 없고 그룹 코드가 기본 키다. 화면에서 더하기만 하고 고치거나 지우지 않는다.
 * 그룹 이름은 지우지 않은 그룹끼리 겹치지 않는다: 설계의 함수 유니크 인덱스(`common_code_group_name_unique`)는 Oracle 에 설계 SQL 로 걸고,
 * 엔티티에는 두지 않는다(JPA 로 적을 수 없다). 서버는 {@link CodeService} 가 같은 규칙으로 미리 검사한다.
 */
@Entity
@Table(name = "common_code_group")
@Getter
@Setter
@NoArgsConstructor
public class CodeGroup extends AuditedRow {

    @Id
    @Column(name = "group_code", length = 30)
    private String groupCode;

    @Column(name = "group_name", nullable = false, length = 100)
    private String name;

    /** 어디에 쓰는지. 추가 내용 칸을 쓰는 그룹은 칸마다 무엇을 적는지도 여기에 적는다. */
    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
