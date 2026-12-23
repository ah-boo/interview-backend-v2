package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.generation.entity.ExpJobDescription;
import com.interview.experienced.generation.repository.ExpJobDescriptionRepository;
import com.interview.experienced.generation.service.ExpJobDescriptions;

/** 지원자에 맞는 JD 찾기와 Agent 로 보낼 글(2026-12-18 사용자 결정: 코드 넷 모두 같아야, 없으면 null, 여럿이면 수정일 늦은 것). */
class ExpJobDescriptionsTest {

    private final ExpApplicantRepository applicants = mock(ExpApplicantRepository.class);
    private final ExpJobDescriptionRepository jds = mock(ExpJobDescriptionRepository.class);
    private final ExpJobDescriptions finder = new ExpJobDescriptions(applicants, jds);

    private static ExpApplicant applicant(String dept, String large, String middle, String small) {
        ExpApplicant a = new ExpApplicant();
        a.setApplicantNumber("EX-T-0001");
        a.setDepartmentCode(dept);
        a.setLargeJobCode(large);
        a.setMiddleJobCode(middle);
        a.setSmallJobCode(small);
        return a;
    }

    private static ExpJobDescription jd(String title) {
        ExpJobDescription j = new ExpJobDescription();
        j.setJobNo("01-01-01-001");
        j.setDepartmentName("메모리사업부");
        j.setLargeJobName("연구개발");
        j.setMiddleJobName("회로설계");
        j.setSmallJobName(title);
        j.setResponsibilities("□ 회로 설계\n - 아날로그 회로 설계");
        j.setNeededCompetency("□ Skill\n - Spice");
        j.setPreferredCompetency(null);
        return j;
    }

    @Test
    void anEmptyCodeMeansNoJd() {
        for (ExpApplicant a : Arrays.asList(applicant(null, "L01", "M01", "S001"), applicant("DIV01", " ", "M01", "S001"),
                applicant("DIV01", "L01", null, "S001"), applicant("DIV01", "L01", "M01", ""))) {
            when(applicants.findById("EX-T-0001")).thenReturn(Optional.of(a));
            assertThat(finder.textFor("EX-T-0001")).isNull();
        }
        verify(jds, never()).findByDepartmentCodeAndLargeJobCodeAndMiddleJobCodeAndSmallJobCodeAndDeletedFalseOrderByUpdatedAtDescIdDesc(
                anyString(), anyString(), anyString(), anyString());
        when(applicants.findById("EX-T-0002")).thenReturn(Optional.<ExpApplicant>empty());
        assertThat(finder.textFor("EX-T-0002")).isNull();
        assertThat(finder.textFor(null)).isNull();
    }

    @Test
    void allFourCodesMustMatchAndTheNewestWins() {
        when(applicants.findById("EX-T-0001")).thenReturn(Optional.of(applicant("DIV01", "L01", "M01", "S001")));
        when(jds.findByDepartmentCodeAndLargeJobCodeAndMiddleJobCodeAndSmallJobCodeAndDeletedFalseOrderByUpdatedAtDescIdDesc(
                "DIV01", "L01", "M01", "S001")).thenReturn(Arrays.asList(jd("새 JD"), jd("옛 JD")));
        assertThat(finder.find("EX-T-0001").getSmallJobName()).isEqualTo("새 JD");
        // 빈 우대역량은 머리째 빠진다
        assertThat(finder.textFor("EX-T-0001")).isEqualTo(
                "[직무] 새 JD (메모리사업부 · 연구개발 · 회로설계)\n[담당업무]\n□ 회로 설계\n - 아날로그 회로 설계\n[필요역량]\n□ Skill\n - Spice");

        // 넷 가운데 하나라도 다르면 조회 결과가 없다(조회가 코드 넷을 모두 조건으로 건다)
        when(applicants.findById("EX-T-0001")).thenReturn(Optional.of(applicant("DIV01", "L01", "M01", "S002")));
        when(jds.findByDepartmentCodeAndLargeJobCodeAndMiddleJobCodeAndSmallJobCodeAndDeletedFalseOrderByUpdatedAtDescIdDesc(
                "DIV01", "L01", "M01", "S002")).thenReturn(Collections.<ExpJobDescription>emptyList());
        assertThat(finder.textFor("EX-T-0001")).isNull();
    }
}
