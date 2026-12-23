package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.newgrad.applicant.entity.NewGradApplicant;
import com.interview.newgrad.generation.entity.NewGradJobDescription;
import com.interview.newgrad.generation.repository.NewGradJobDescriptionRepository;
import com.interview.support.ApiTestSupport;

/**
 * 신입 JD 표(`ITV_NEW_JD_MST`. 2026-12-23)와 지원자를 맞추는 조회: 지원부문 · 지원직군이 모두 같은 JD(시즌은 보지 않는다).
 * 지운 JD 는 빼고 수정일이 늦은 것부터 준다. 긴 글(CLOB)은 자르지 않고 그대로 돌아온다.
 */
class NewGradJobDescriptionTest extends ApiTestSupport {

    @Autowired
    private NewGradJobDescriptionRepository jds;

    private NewGradJobDescription jd(String division, String job, String role, LocalDateTime at) {
        NewGradJobDescription j = new NewGradJobDescription();
        j.setApplyDivision(division);
        j.setJobCategory(job);
        j.setJobDescription("직무 소개");
        j.setResponsibilities(role);
        j.setRecommendedCourses("전기전자(HW): 전자기학");
        j.setNeededCompetency("필요역량");
        j.setPreferredCompetency("우대역량");
        j.stamp(AuditedRow.SYSTEM, at);
        return jds.save(j);
    }

    @Test
    void applicantFindsTheJdOfItsDivisionAndJob() {
        // 테스트들이 DB 를 같이 쓰므로 다른 데서 만든 JD 와 겹치지 않는 사업부 이름을 쓴다
        String division = "메모리사업부" + (System.nanoTime() % 100000L);
        LocalDateTime now = Times.now();
        StringBuilder longRole = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            longRole.append("공정 설계 ");   // 한글 약 12000바이트: VARCHAR2 한도(4000바이트)를 넘는 글
        }
        jd(division, "반도체공정설계", "옛 글", now.minusDays(1));
        NewGradJobDescription latest = jd(division, "반도체공정설계", longRole.toString(), now);
        NewGradJobDescription removed = jd(division, "반도체공정설계", "지운 글", now.plusDays(1));
        removed.remove(AuditedRow.SYSTEM, now.plusDays(1));
        jds.save(removed);
        jd(division, "반도체공정기술", "다른 직무", now);
        jd("Foundry" + division, "반도체공정설계", "다른 사업부", now);

        NewGradApplicant applicant = new NewGradApplicant();
        applicant.setApplyDivision(division);
        applicant.setJobCategory("반도체공정설계");

        List<NewGradJobDescription> found = jds
                .findByApplyDivisionAndJobCategoryAndDeletedFalseOrderByUpdatedAtDescIdDesc(
                        applicant.getApplyDivision(), applicant.getJobCategory());

        assertThat(found).as("같은 지원부문 · 지원직군의 지우지 않은 JD 만").hasSize(2);
        assertThat(found.get(0).getId()).as("수정일이 늦은 것부터").isEqualTo(latest.getId()).startsWith("NJD");
        assertThat(found.get(0).getResponsibilities()).as("긴 글을 자르지 않는다").isEqualTo(longRole.toString());
    }
}
