package com.interview.newgrad.generation.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 신입 JD(직무 소개서). 표 `ITV_NEW_JD_MST`(`docs/db-v2/20261204/new-grad-db.sql`. 2026-12-23 사용자 결정).
 * 사업부 × 직무 하나가 한 줄(공채 JD 자료의 직무 한 개). 채용 시즌마다 두지 않고 최신 것만 둔다. 넣는 길(화면 · 파일)은 아직 없다. 표만 먼저 만들었다.
 * - 지원자와 맞추기: 지원부문({@link #applyDivision}) = 지원자의 지원부문, 지원직군({@link #jobCategory}) = 지원자의
 *   지원직군(`ITV_NEW_APLCNT_MST` 의 같은 이름 칸). 코드가 없어 글자가 정확히 같아야 한다.
 * - 유니크 제약이 없으므로 넣는 쪽이 같은 지원부문 · 지원직군의 줄이 있는지 먼저 확인한다(있으면 그 줄을 고친다).
 * - 담당업무 · 추천 과목 · 필요역량 · 우대역량은 CLOB 이다(자료의 글을 자르지 않는다. 담당업무는 4000바이트를 넘는 직무가 있다).
 */
@Entity
@Table(name = "ITV_NEW_JD_MST",
        indexes = @Index(name = "IX_ITV_NEW_JD_MST_01", columnList = "APLY_DIV, JOB_CTGR"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradJobDescription extends AuditedRow {

    @Id
    @GeneratedValue(generator = "newGradJobDescriptionId")
    @GenericGenerator(name = "newGradJobDescriptionId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_NEW_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "NJD") })
    @Column(name = "JD_ID", length = 20)
    private String id;

    /** 지원부문(사업부). 지원자의 지원부문과 맞춘다. 예 "메모리사업부" */
    @Column(name = "APLY_DIV", length = 50)
    private String applyDivision;

    /** 지원직군(직무). 지원자의 지원직군과 맞춘다. 예 "반도체공정설계" */
    @Column(name = "JOB_CTGR", length = 50)
    private String jobCategory;

    /** 직무 소개(직무가 하는 일을 한두 문장으로) */
    @Column(name = "JOB_DSCR_TXT", length = 1000)
    private String jobDescription;

    /** 담당업무(Role) */
    @Lob
    @Column(name = "RESP_TXT")
    private String responsibilities;

    /** 추천 과목(Recommended Subject. 전공마다) */
    @Lob
    @Column(name = "RCMD_CRS_TXT")
    private String recommendedCourses;

    /** 필요역량(Requirements) */
    @Lob
    @Column(name = "NEED_CMPTNC_TXT")
    private String neededCompetency;

    /** 우대역량(Pluses) */
    @Lob
    @Column(name = "PREF_CMPTNC_TXT")
    private String preferredCompetency;
}
