package com.interview.seed;

import java.util.ArrayList;
import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.agentconfig.InterviewType;
import com.interview.common.Times;
import com.interview.questionbank.QuestionBankItem;
import com.interview.questionbank.QuestionBankRepository;
import com.interview.user.UserAccount;
import com.interview.user.UserAccountRepository;
import com.interview.user.UserRole;

import lombok.RequiredArgsConstructor;

/**
 * local 프로파일의 시드 데이터. 모두 가짜 데이터다(실제 사람·회사 정보가 아니다).
 * DB 가 비어 있을 때(사용자가 한 명도 없을 때) 한 번만 넣는다. 다시 넣으려면 ./data/ 폴더를 지운다.
 *
 * 들어가는 것: 사용자 6명과 질문 은행. 신입 · 경력의 지원자 · 일정 · 질문은 각 기능의 견본(NewGradSeed, ExperiencedSeed)이 넣는다.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
@Order(10)
@RequiredArgsConstructor
public class LocalSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalSeedRunner.class);

    private final PlatformTransactionManager transactionManager;
    private final UserAccountRepository userRepository;
    private final QuestionBankRepository questionBankRepository;

    @Override
    public void run(ApplicationArguments args) {
        new TransactionTemplate(transactionManager).execute(status -> {
            if (userRepository.count() == 0) {
                seed();
                log.info("시드 데이터를 넣었습니다. dev-login 사번: E1001(ADMIN), E1002~E1006(INTERVIEWER)");
            }
            return null;
        });
    }

    private void seed() {
        user("E1001", "김서연", "People팀", UserRole.ADMIN, "SW");
        user("E1002", "박준호", "SW개발1팀", UserRole.INTERVIEWER, "SW", "AI");
        user("E1003", "이하린", "HW설계팀", UserRole.INTERVIEWER, "HW");
        user("E1004", "최민재", "AI연구소", UserRole.INTERVIEWER, "AI", "SW");
        user("E1005", "정유진", "경영지원팀", UserRole.INTERVIEWER, "MGMT");
        user("E1006", "한지후", "플랫폼개발팀", UserRole.INTERVIEWER, "SW", "HW", "MGMT");
        seedQuestionBank();
    }

    private UserAccount user(String employeeNo, String name, String department, UserRole role, String... jobCodes) {
        UserAccount u = new UserAccount();
        u.setEmployeeNo(employeeNo);
        u.setName(name);
        u.setDepartment(department);
        u.setRole(role);
        u.setJobCodes(new ArrayList<String>(Arrays.asList(jobCodes)));
        return userRepository.save(u);
    }

    private void seedQuestionBank() {
        bank("SW", InterviewType.JOB, "CS기초", "프로세스와 스레드의 차이를 설명하고, 스레드를 쓸 때 주의할 점을 말해 주세요.");
        bank("SW", InterviewType.JOB, "CS기초", "해시 테이블의 충돌을 처리하는 방법을 비교해 주세요.");
        bank("SW", InterviewType.JOB, "설계", "트래픽이 10배로 늘면 지금 설계에서 어디가 먼저 문제가 됩니까?");
        bank("SW", InterviewType.JOB, "데이터베이스", "인덱스가 오히려 성능을 떨어뜨리는 경우를 설명해 주세요.");
        bank("SW", null, "협업", "코드 리뷰에서 의견이 갈렸을 때 어떻게 정리했습니까?");
        bank("SW", InterviewType.JOB, "장애 대응", "가장 기억에 남는 장애와 그 뒤에 바꾼 것을 말해 주세요.");
        bank("HW", InterviewType.JOB, "회로", "풀업 저항의 값을 정할 때 무엇을 고려합니까?");
        bank("HW", InterviewType.JOB, "회로", "신호 반사가 생기는 이유와 줄이는 방법을 설명해 주세요.");
        bank("HW", InterviewType.JOB, "검증", "오실로스코프로 타이밍 문제를 찾았던 경험을 말해 주세요.");
        bank("HW", InterviewType.JOB, "설계", "전원 설계에서 디커플링 커패시터를 배치하는 기준은 무엇입니까?");
        bank("HW", null, "양산", "시제품과 양산품의 차이 때문에 생긴 문제를 겪은 적이 있습니까?");
        bank("HW", InterviewType.JOB, "설계", "가장 어려웠던 보드 설계와 그 이유를 말해 주세요.");
        bank("AI", InterviewType.JOB, "기계학습", "과적합을 확인하는 방법과 줄이는 방법을 설명해 주세요.");
        bank("AI", InterviewType.JOB, "기계학습", "정밀도와 재현율 가운데 무엇을 우선할지 어떻게 정합니까?");
        bank("AI", InterviewType.JOB, "실험", "실험 결과가 재현되지 않을 때 무엇부터 확인합니까?");
        bank("AI", InterviewType.JOB, "서빙", "모델 응답 시간을 줄였던 경험을 말해 주세요.");
        bank("AI", null, "데이터", "학습 데이터의 품질 문제를 어떻게 찾았습니까?");
        bank("AI", InterviewType.JOB, "제품화", "연구 결과를 제품에 넣으면서 포기한 것은 무엇입니까?");
        bank("MGMT", InterviewType.JOB, "회계", "발생주의와 현금주의의 차이를 예를 들어 설명해 주세요.");
        bank("MGMT", InterviewType.JOB, "분석", "비용이 갑자기 늘었을 때 원인을 찾는 순서를 말해 주세요.");
        bank("MGMT", InterviewType.JOB, "문서", "보고서를 쓸 때 가장 먼저 정하는 것은 무엇입니까?");
        bank("MGMT", InterviewType.JOB, "규정", "규정과 현장의 요구가 부딪혔을 때 어떻게 처리했습니까?");
        bank("MGMT", null, "소통", "다른 부서의 협조를 얻기 어려웠던 경험을 말해 주세요.");
        bank(null, InterviewType.PERSONALITY, "협업", "팀에서 의견이 충돌했을 때 본인은 어떤 역할을 했습니까?");
        bank(null, InterviewType.PERSONALITY, "협업", "함께 일하기 어려웠던 사람과 어떻게 일했습니까?");
        bank(null, InterviewType.PERSONALITY, "책임감", "맡은 일을 기한 안에 못 끝낼 것 같았을 때 어떻게 했습니까?");
        bank(null, InterviewType.PERSONALITY, "성장", "최근 1년 동안 새로 배운 것과 배운 방법을 말해 주세요.");
        bank(null, InterviewType.PERSONALITY, "성장", "받았던 피드백 가운데 가장 받아들이기 어려웠던 것은 무엇입니까?");
        bank(null, InterviewType.PERSONALITY, "가치관", "일할 때 절대 타협하지 않는 원칙이 있습니까?");
        bank(null, null, "지원동기", "여러 회사 가운데 우리 회사를 고른 이유는 무엇입니까?");
        bank(null, null, "마무리", "마지막으로 하고 싶은 말이나 질문이 있습니까?");
    }

    private void bank(String jobCode, InterviewType type, String category, String text) {
        QuestionBankItem item = new QuestionBankItem();
        item.setJobCode(jobCode);
        item.setInterviewType(type);
        item.setCategory(category);
        item.setText(text);
        item.setCreatedAt(Times.now());
        questionBankRepository.save(item);
    }
}
