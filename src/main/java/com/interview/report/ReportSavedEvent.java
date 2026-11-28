package com.interview.report;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 리포트 작업이 성공해 새 버전이 저장됐다. 리포트 뒤에 이어지는 일(경력 면접의 메일 발송)이 이 알림을 듣는다. */
@Getter
@AllArgsConstructor
public class ReportSavedEvent {

    private final Long interviewId;

    /** 그 리포트의 근거. REFINED = 면접 뒤 다시 받아 적은 전사(사후 STT 보정본)로 만든 리포트. */
    private final ReportBasis basis;
}
