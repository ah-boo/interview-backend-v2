package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 계정 칸에 값을 넣는 곳의 목록(2026-12-19 사용자 규칙).
 * <ol>
 * <li>계정을 넣을 때는 사내 USERS 에서 찾아 그 녹스아이디(USERS.KNOX_ID 의 값)를 넣는다. 밖에서 받은 글자(채용 시스템 뷰 · 올린 파일 · 설정)를
 * 그대로 넣지 않는다: {@code PersonDirectory.find} · {@code resolveAll} 로 찾은 사람의 ID 를 넣고, 없으면 넣지 않는다.</li>
 * <li>이름 · 부서 · 메일 같은 개인 정보는 저장하지 않고 그 ID 로 USERS 에서 읽는다({@code PersonDirectory}).</li>
 * </ol>
 * 계정 칸(USR_ID · MAIN_INTVR_ID · RECRTR_ID)을 채우는 코드가 늘거나 줄면 이 테스트가 실패한다. 그때는 넣는 값이 어디서 오는지 보고
 * (로그인 토큰의 ID 이거나, USERS 에서 찾은 값이거나, 그렇게 저장된 값을 옮긴 것이어야 한다) 아래 목록을 고친다. 규칙을 지키지 않는 곳을
 * 통과시키려고 목록에 더하지 않는다. 등록 · 수정아이디(REG_ID · UPD_ID · STRT_ID 등)는 로그인 토큰의 ID 나 SYSTEM 만 넣는다.
 */
class AccountColumnWriteTest {

    private static final Pattern WRITE = Pattern.compile("\\.(setUserId|setMainInterviewerId|setRecruiterId)\\(");

    @Test
    void everyPlaceThatFillsAnAccountColumnIsOnTheReviewedList() throws Exception {
        Map<String, Integer> reviewed = new TreeMap<String, Integer>();
        // 경력 면접위원: knownInterviewers 가 USERS 에서 찾은 값(없으면 409 EXP_INTERVIEWER_NOT_FOUND)
        reviewed.put("experienced/schedule/service/ExpInterviewSchedules.java", 1);
        // 메일 받는 사람: 면접위원 표에 저장된 값을 옮긴다
        reviewed.put("experienced/report/service/ExpMailWork.java", 1);
        // 메인 면접위원 · 꼬리 질문 채택 · 물었음 표시: 로그인 토큰의 ID
        reviewed.put("experienced/room/service/ExpRoomService.java", 3);
        // 채용담당자: ExpStore.resolveRecruiters 가 USERS 의 값으로 바꿔 둔 줄(없으면 409 EXP_RECRUITER_NOT_FOUND)
        reviewed.put("experienced/common/service/ExpRows.java", 1);
        reviewed.put("experienced/common/service/ExpStore.java", 1);
        // 신입 물었음 표시: 로그인 토큰의 ID
        reviewed.put("newgrad/generation/service/NewGradAskedMarks.java", 1);
        // 신입 면접위원: 파일은 USERS 에서 찾은 값(없으면 400 KNOX_ID_NOT_FOUND), 화면에서 넣기는 USERS 에서 찾은 사람이나 이미 저장된 사람
        reviewed.put("newgrad/schedule/service/NewGradScheduleStore.java", 1);
        // 관리자 추가 · 처음 관리자(USERS 에서 찾은 값), 면접위원 권한(면접위원 표에 저장된 값)
        reviewed.put("user/service/PermissionService.java", 2);

        Map<String, Integer> found = new TreeMap<String, Integer>();
        File root = new File("src/main/java/com/interview");
        scan(root, root, found);
        // 사내 USERS 표의 견본을 넣는 곳(HrUser 의 USER_ID 칸. 우리 계정 칸이 아니다)
        found.remove("user/service/HrSampleSeed.java");
        assertThat(found).as("계정 칸을 채우는 곳이 바뀌었다. 넣는 값이 로그인 토큰의 ID 이거나 사내 USERS 에서 찾은 녹스아이디인지 확인하고 목록을 고친다")
                .isEqualTo(reviewed);
    }

    private static void scan(File root, File dir, Map<String, Integer> found) throws Exception {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isDirectory()) {
                scan(root, f, found);
            } else if (f.getName().endsWith(".java")) {
                Matcher m = WRITE.matcher(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                int n = 0;
                while (m.find()) {
                    n++;
                }
                if (n > 0) {
                    found.put(root.toURI().relativize(f.toURI()).getPath(), Integer.valueOf(n));
                }
            }
        }
    }
}
