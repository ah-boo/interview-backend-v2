package com.interview.code;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 코드(API 명세 16장). 그룹 안의 값 하나다. 새 DB 구상의 표 `common_code`(`docs/db-v2/20261204/system-db.md` 3.5).
 * 다른 표에는 코드 값이 글자로 저장되고, 화면은 이 표에서 이름 · 순서 · 추가 내용을 읽어 붙인다. 지우지 않고 사용을 끈다.
 * 코드 이름은 그룹 안에서 지우지 않은 코드끼리 겹치지 않는다: 설계의 함수 유니크 인덱스(`common_code_name_unique`)는 Oracle 에 설계 SQL 로 걸고,
 * 엔티티에는 두지 않는다(JPA 로 적을 수 없다). 서버는 {@link CodeService} 가 같은 규칙으로 미리 검사한다.
 */
@Entity
@Table(name = "common_code")
@IdClass(CommonCodeId.class)
@Getter
@Setter
@NoArgsConstructor
public class CommonCode extends AuditedRow {

    @Id
    @Column(name = "group_code", length = 30)
    private String groupCode;

    /** 코드 값. 다른 표에 저장되는 값이라 정한 뒤에는 바꾸지 않는다. */
    @Id
    @Column(name = "code", length = 30)
    private String code;

    @Column(name = "code_name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 1000)
    private String description;

    /** 추가 내용 1 · 2 · 3. 무엇을 적는지는 그룹의 설명을 따른다. 쓰지 않으면 NULL. */
    @Column(name = "extra_value_1", length = 1000)
    private String extra1;

    @Column(name = "extra_value_2", length = 1000)
    private String extra2;

    @Column(name = "extra_value_3", length = 1000)
    private String extra3;

    /** 상태 배지의 점 색: 코드 그룹 STATUS_COLOR 의 코드(예 RED). NULL 이면 점 없이 글자만(새 DB 구상 system-db.md 3.5. 2026-12-06). */
    @Column(name = "badge_tone", length = 30)
    private String tone;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Convert(converter = YnConverter.class)
    @Column(name = "is_enabled", nullable = false, length = 1)
    private Boolean enabled;

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }
}
