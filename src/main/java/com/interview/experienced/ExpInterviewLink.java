package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 가져온 면접 일정 한 줄(채용 시스템의 면접 번호)과 우리 면접(IV_INTERVIEW)을 잇는다.
 * 면접에 없는 값(장소)을 여기에 둔다. 날짜 · 시각 · 면접위원은 가져온 줄(IV_EX_TABLE 의 면접 일정)에도 있다.
 */
@Entity
@Table(name = "IV_EX_INTERVIEW", uniqueConstraints = {
        @UniqueConstraint(name = "UK_IV_EX_INTERVIEW_SRC", columnNames = "SOURCE_INTERVIEW_ID"),
        @UniqueConstraint(name = "UK_IV_EX_INTERVIEW_IV", columnNames = "INTERVIEW_ID") })
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewLink {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivExInterviewSeq")
    @SequenceGenerator(name = "ivExInterviewSeq", sequenceName = "IV_EX_INTERVIEW_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    /** 채용 시스템이 준 면접 번호(면접 일정 줄의 interview_id). */
    @Column(name = "SOURCE_INTERVIEW_ID", nullable = false, length = 60)
    private String sourceInterviewId;

    @Column(name = "INTERVIEW_ID", nullable = false)
    private Long interviewId;

    /** 채용 시스템의 지원자 ID. */
    @Column(name = "APPLICANT_ID", nullable = false, length = 50)
    private String applicantId;

    /** 면접 장소(건물 · 호실). */
    @Column(name = "ROOM_NAME", length = 200)
    private String roomName;
}
