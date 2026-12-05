package com.interview.agentconfig;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Table;

import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 리포트 작성 설정(에이전트 1 : 1). 새 DB 구상의 표 `report_setting`(`agent-db.md` 3.5). 기본 키가 에이전트 ID 다.
 * 리포트 항목은 {@link ReportItem}. 항목만 고쳐 저장해도 이 줄의 수정 칸을 함께 고친다(화면이 탭 전체를 한 번에 저장한다).
 * 서버가 기본값으로 채운 줄(수정아이디 SYSTEM)은 "저장한 적 없음"이다.
 */
@Entity
@Table(name = "report_setting")
@Getter
@Setter
@NoArgsConstructor
public class ReportSetting extends AuditedRow {

    @Id
    @Column(name = "agent_id", length = 20)
    private String agentId;

    /** 리포트 항목마다 정리할 내용: 잘 드러난 부분. */
    @Convert(converter = YnConverter.class)
    @Column(name = "include_good", nullable = false, length = 1)
    private Boolean includeGood = Boolean.FALSE;

    /** 미흡했던 부분(API 의 include.bad). */
    @Convert(converter = YnConverter.class)
    @Column(name = "include_weak", nullable = false, length = 1)
    private Boolean includeBad = Boolean.FALSE;

    /** 확인되지 않은 부분. */
    @Convert(converter = YnConverter.class)
    @Column(name = "include_unknown", nullable = false, length = 1)
    private Boolean includeUnknown = Boolean.FALSE;

    /** 근거가 된 답변 인용. */
    @Convert(converter = YnConverter.class)
    @Column(name = "include_quote", nullable = false, length = 1)
    private Boolean includeQuote = Boolean.FALSE;

    /** 리포트 작성 지침. */
    @Lob
    @Column(name = "writing_guide", nullable = false)
    private String prompt;

    public boolean isIncludeGood() {
        return Boolean.TRUE.equals(includeGood);
    }

    public boolean isIncludeBad() {
        return Boolean.TRUE.equals(includeBad);
    }

    public boolean isIncludeUnknown() {
        return Boolean.TRUE.equals(includeUnknown);
    }

    public boolean isIncludeQuote() {
        return Boolean.TRUE.equals(includeQuote);
    }
}
