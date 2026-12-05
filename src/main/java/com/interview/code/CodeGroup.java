package com.interview.code;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 코드 그룹(API 명세 16장). 그룹 하나가 값 목록 하나다. 새 DB 설계의 표 `common_code_group`(`docs/db-v2/db-design.md` 3.59).
 * 번호 칸이 없고 그룹 코드가 기본 키다. 화면에서 더하기만 하고 고치거나 지우지 않는다.
 */
@Entity
@Table(name = "common_code_group", uniqueConstraints = @UniqueConstraint(name = "common_code_group_group_name_unique", columnNames = "group_name"))
@Getter
@Setter
@NoArgsConstructor
public class CodeGroup {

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

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 화면에서 그룹을 더한 관리자의 사번. 서버가 처음 넣은 줄은 NULL. */
    @Column(name = "created_by", length = 30)
    private String createdBy;
}
