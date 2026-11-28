package com.interview.newgrad;

import java.time.LocalDate;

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
 * 화면에서 고친 조의 면접일. 조의 날짜는 지원자 줄에서 오는데, 화면에서 지원자를 모두 뺀 조도 날짜와 함께 남아야 해서 따로 적어 둔다.
 * 지원자 일정 파일을 다시 올리면 모두 지운다.
 */
@Entity
@Table(name = "IV_NG_GROUP", uniqueConstraints = @UniqueConstraint(name = "UK_IV_NG_GROUP_CODE", columnNames = "GROUP_CODE"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradGroupMeta {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivNgGroupSeq")
    @SequenceGenerator(name = "ivNgGroupSeq", sequenceName = "IV_NG_GROUP_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    /** 평가위원조. */
    @Column(name = "GROUP_CODE", nullable = false, length = 50)
    private String groupCode;

    @Column(name = "INTERVIEW_DATE")
    private LocalDate interviewDate;
}
