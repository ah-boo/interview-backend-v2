package com.interview.experienced.sync.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpRows;
import com.interview.experienced.common.service.ExperiencedProperties;

import lombok.RequiredArgsConstructor;

/**
 * 지어낸 견본을 주는 구현(app.experienced.source=fake). 고객 채용 시스템을 부르지 않는다. 이름 · 회사 · 학교는 모두 지어낸 것이다.
 * 언제 불러도 같은 사람이 나온다. 면접일은 부르는 날을 기준으로 지난 평일 사흘 ~ 앞으로 나흘에 놓아, 지난 면접과 남은 면접이 함께 보인다.
 * 블라인드 칸(성별 · 국적)도 일부러 넣어 준다. 가져오는 쪽이 저장하기 전에 버리는지 볼 수 있게 하려는 것이다.
 * 병역은 2026-12-15 부터 블라인드가 아니다: 저장만 하고 화면 · AI 로 가는 줄에는 주지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "app.experienced", name = "source", havingValue = "fake", matchIfMissing = true)
@RequiredArgsConstructor
public class FakeExperiencedSource implements ExperiencedSource {

    private static final String[] SURNAMES = { "김", "이", "박", "최", "정", "강", "조", "윤", "장", "임", "한", "오" };
    private static final String[] GIVEN = { "태현", "수진", "동욱", "미경", "성민", "지혜", "재훈", "은정", "상우", "혜진", "준영", "소영", "현철",
            "유리", "민호", "경아" };
    /** [코드, 이름] */
    private static final String[][] DEPARTMENTS = { { "D110", "가상사업부 저장소자개발실" }, { "D210", "견본사업부 회로개발실" },
            { "D310", "예시사업부 공정개발팀" }, { "D410", "예시연구소 공정개발실" }, { "D510", "가상AI센터" }, { "D610", "견본총괄 패키지개발팀" } };
    private static final String[] TYPES = { "CAREER", "PHD", "CAREER", "CAREER_MASTER", "CAREER", "PHD", "CAREER_PHD", "CAREER",
            "CAREER_MASTER", "CAREER", "PHD", "CAREER" };
    /** [전공계열, 전공, 직무, 연구 주제] */
    private static final String[][] FIELDS = { { "전기전자", "전자공학", "회로설계", "저전력 메모리 셀 구조와 읽기 안정성 개선" },
            { "전산/컴퓨터", "컴퓨터공학", "소프트웨어개발", "대규모 로그 처리 파이프라인의 지연 시간 단축" },
            { "재료/금속", "신소재공학", "반도체공정설계", "원자층 증착 박막의 균일도와 결함 밀도 분석" },
            { "화학/화공", "화학공학", "반도체공정기술", "습식 식각 공정의 선택비 향상" },
            { "전산/컴퓨터", "인공지능학", "AI 엔지니어", "설비 센서 데이터 기반 이상 탐지 모델" },
            { "기계", "기계공학", "설비기술", "웨이퍼 이송 로봇의 진동 저감 설계" } };
    private static final String[] COMPANIES = { "한빛반도체", "새솔시스템즈", "가람테크", "누리소프트", "미래디스플레이", "동해머티리얼즈" };
    private static final String[] SCHOOLS = { "한빛대학교", "새솔대학교", "가람대학교", "누리대학교" };
    private static final String[] CHANNELS = { "직접지원", "헤드헌터", "사내추천", "채용설명회" };
    /** 채용담당자 사번: 사람 정보 견본의 인사 담당 쪽 사람(면접위원 일정에는 넣지 않은 사번) */
    private static final String[] RECRUITERS = { "E1001", "E1009", "E1010", "E1011" };
    private static final String[] TITLES = { "선임", "책임", "파트장", "수석" };
    private static final String[] TASKS = { "양산 이관", "수율 개선", "신규 공정 평가", "성능 최적화", "불량 분석" };

    private static final int[] DAY_OFFSETS = { -3, -2, -1, 0, 1, 2, 3, 4 };
    private static final String[] SLOTS = { "09:00", "10:00", "11:00", "13:30", "14:30", "15:30", "16:30" };
    private static final String[] JOB_INTERVIEWERS = { "강민수", "윤서현", "장우석", "임하늘", "한도겸", "오세린", "서준기", "신다은", "권태오",
            "황보영", "안재석", "송이나", "전우람", "홍세영", "문지환", "배수아", "남궁현", "류소민" };
    private static final String[][] EXEC_INTERVIEWERS = { { "고영철", "가상사업부" }, { "민경숙", "인사팀" }, { "변상호", "견본사업부" },
            { "설은주", "인사팀" }, { "탁재윤", "예시사업부" }, { "함정민", "예시연구소" } };
    /** 사용자 시드의 면접위원: [자리, 사번, 이름, 부서, 녹스아이디]. 자리마다 정한 칸(slots)의 기술면접에 들어간다. */
    private static final String[][] DEMO = { { "0", "E1002", "박준호", "SW개발1팀", "E1002" }, { "0", "E1003", "이하린", "HW설계팀", "E1003" },
            { "1", "E1004", "최민재", "AI연구소", "E1004" } };
    private static final int[][] DEMO_SLOTS = { { 1, 3, 5 }, { 0, 2, 4 }, { 1, 4, 6 } };

    private final ExperiencedProperties props;

    private int count() {
        return Math.max(1, props.getFake().getApplicants());
    }

    public static String applicantId(int i) {
        return String.format("EX-2026-%04d", Integer.valueOf(i + 1));
    }

    private static String type(int i) {
        return TYPES[i % TYPES.length];
    }

    private static boolean hasPhd(String t) {
        return "PHD".equals(t) || "CAREER_PHD".equals(t);
    }

    private static boolean hasMaster(String t) {
        return "CAREER_MASTER".equals(t) || hasPhd(t);
    }

    private static boolean hasWork(String t) {
        return !"PHD".equals(t);
    }

    private static String name(int i) {
        return SURNAMES[(i * 3) % SURNAMES.length] + GIVEN[(i * 7 + (i / 12) * 3) % GIVEN.length];
    }

    private static String[] dept(int i) {
        return DEPARTMENTS[(i * 5) % DEPARTMENTS.length];
    }

    private static String[] field(int i) {
        return FIELDS[(i * 3) % FIELDS.length];
    }

    private static int works(int i) {
        return hasWork(type(i)) ? 2 + (i % 3) : 0;
    }

    private static String ymd(int y, int m, int d) {
        return String.format("%04d-%02d-%02d", Integer.valueOf(y), Integer.valueOf(m), Integer.valueOf(d));
    }

    /** 오늘에서 평일로 n일 떨어진 날(주말은 건너뛴다). */
    static LocalDate bizDay(int n) {
        LocalDate d = Times.today();
        int left = Math.abs(n);
        while (left > 0) {
            d = d.plusDays(n > 0 ? 1 : -1);
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                left--;
            }
        }
        return d;
    }

    @Override
    public Map<String, List<ObjectNode>> fetchApplicants(LocalDateTime since) {
        Map<String, List<ObjectNode>> all = fetch();
        Set<String> wanted = new HashSet<String>();
        for (ObjectNode a : all.get(ExpKinds.APPLICANT)) {
            LocalDateTime basis = ExpRows.dateTime(a.path("source_updated_at").asText(""));
            if (since == null || basis == null || !basis.isBefore(since)) {
                wanted.add(a.path("applicant_id").asText());
            }
        }
        Map<String, List<ObjectNode>> out = new LinkedHashMap<String, List<ObjectNode>>();
        for (Map.Entry<String, List<ObjectNode>> e : all.entrySet()) {
            if (ExpKinds.INTERVIEW.equals(e.getKey())) {
                continue;
            }
            List<ObjectNode> rows = new ArrayList<ObjectNode>();
            for (ObjectNode r : e.getValue()) {
                if (wanted.contains(r.path("applicant_id").asText())) {
                    rows.add(r);
                }
            }
            out.put(e.getKey(), rows);
        }
        return out;
    }

    @Override
    public List<ObjectNode> fetchInterviews(LocalDate from) {
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        for (ObjectNode r : fetch().get(ExpKinds.INTERVIEW)) {
            if (from == null || r.path("interview_date").asText("").compareTo(from.toString()) >= 0) {
                out.add(r);
            }
        }
        return out;
    }

    /** 견본 전부: 종류 → 줄(면접 일정 포함). 지원자의 기준일(source_updated_at)은 사흘 전 아침이라 다시 가져올 때(7일 범위)도 읽히고, 내용이 같아 "변경 없음"이다. */
    public Map<String, List<ObjectNode>> fetch() {
        Map<String, List<ObjectNode>> out = new LinkedHashMap<String, List<ObjectNode>>();
        for (String[] t : ExpKinds.TABLES) {
            out.put(t[0], new ArrayList<ObjectNode>());
        }
        int n = count();
        for (int i = 0; i < n; i++) {
            String id = applicantId(i);
            String t = type(i);
            String[] f = field(i);

            ObjectNode a = Json.object();
            a.put("applicant_id", id);
            a.put("name", name(i));
            a.put("gender", i % 3 == 1 ? "여" : "남");
            a.put("nationality", "대한민국");
            a.put("military_status", i % 3 == 1 ? "비대상" : "군필");
            a.put("military_period", i % 3 == 0 ? "2010-03 ~ 2011-12" : "");
            a.put("sourcing_channel", CHANNELS[i % CHANNELS.length]);
            a.put("apply_dept_code", dept(i)[0]);
            a.put("apply_dept_name", dept(i)[1]);
            // JD 를 찾을 코드 넷(2026-12-18. 지어낸 값): 사업부는 사람 정보 견본(people/sample-departments.tsv)에 있는 부서 코드
            a.put("dept_code", dept(i)[0]);
            a.put("large_job_code", "LJ" + (1 + i % 3));
            a.put("middle_job_code", "MJ" + (1 + i % 3) + (1 + i % 2));
            a.put("small_job_code", "SJ" + (1 + i % 3) + (1 + i % 2) + (1 + i % 4));
            // 채용담당자 사번(ITV_EXP_APLCNT_MST.RECRTR_ID): 화면이 사람 정보에서 이름을 찾는다. 사람 정보 견본(people/sample-people.tsv)에 있는 사번을 쓴다(2026-12-16)
            a.put("recruiter_code", RECRUITERS[i % RECRUITERS.length]);
            a.put("data_base_date", Times.today().minusDays(7).toString());
            a.put("source_updated_at", Times.today().minusDays(3).atTime(9, 0).plusMinutes(i).toString() + ":00");
            out.get(ExpKinds.APPLICANT).add(a);

            // 학력
            int start = 2004 + (i % 8);
            boolean integrated = hasPhd(t) && i % 4 == 1;
            int seq = 0;
            out.get(ExpKinds.EDUCATION).add(education(id, ++seq, "학사", start, start + 4, !hasMaster(t), i, f, false, false));
            if (hasMaster(t) && !integrated) {
                out.get(ExpKinds.EDUCATION).add(education(id, ++seq, "석사", start + 4, start + 6, !hasPhd(t), i, f, true, false));
            }
            if (hasPhd(t)) {
                out.get(ExpKinds.EDUCATION).add(education(id, ++seq, "박사", integrated ? start + 4 : start + 6,
                        integrated ? start + 10 : start + 11, true, i, f, true, integrated));
            }

            // 근무경력
            for (ObjectNode w : workRows(i)) {
                out.get(ExpKinds.WORK).add(w);
            }

            // 연구경력
            int research = hasPhd(t) ? 2 : "CAREER_MASTER".equals(t) ? 1 : 0;
            for (int k = 0; k < research; k++) {
                ObjectNode r = Json.object();
                r.put("applicant_id", id);
                r.put("seq", k + 1);
                r.put("research_org", k == 0 ? SCHOOLS[i % SCHOOLS.length] + " " + f[2] + " 연구실" : "산학협력단 공동과제");
                r.put("start_date", ymd(2014 + (i % 6) + k * 2, 3, 1));
                r.put("end_date", ymd(2016 + (i % 6) + k * 2, 2, 20));
                r.put("research_title", k == 0 ? f[3] : f[3] + "의 양산 적용성 검토");
                r.put("research_detail", f[3] + "을(를) 주제로 실험을 설계하고 결과를 분석했습니다.");
                out.get(ExpKinds.RESEARCH).add(r);
            }

            // 어학자격
            ObjectNode c = Json.object();
            c.put("applicant_id", id);
            c.put("seq", 1);
            c.put("category", "어학");
            c.put("cert_name", i % 2 == 1 ? "OPIc" : "TOEIC");
            c.put("language", "영어");
            c.put("grade_score", i % 2 == 1 ? "IH" : String.valueOf(780 + ((i * 23) % 200)));
            out.get(ExpKinds.CERT).add(c);

            // 면담/지원활동
            if (i % 2 == 0) {
                ObjectNode x = Json.object();
                x.put("applicant_id", id);
                x.put("seq", 1);
                x.put("activity_type", i % 4 == 0 ? "면담" : "지원활동");
                x.put("activity_name", i % 4 == 0 ? "사전 직무 면담" : "채용 설명회 참석");
                String day = Times.today().minusDays(40 + (i % 15)).toString();
                x.put("start_date", day);
                x.put("end_date", day);
                x.put("activity_detail", i % 4 == 0 ? dept(i)[1] + " 담당자와 직무 내용을 이야기했습니다." : "설명회에서 지원 부서의 과제를 듣고 지원을 결정했습니다.");
                out.get(ExpKinds.ACTIVITY).add(x);
            }

            // 지원동기(문항마다 한 줄. 순번은 오지 않는다)
            ObjectNode m1 = Json.object();
            m1.put("applicant_id", id);
            m1.put("item_name", "지원 동기");
            m1.put("content", dept(i)[1] + "의 과제가 지금까지 해 온 " + f[1] + " 분야의 일과 맞닿아 있어 지원했습니다.");
            out.get(ExpKinds.MOTIVATION).add(m1);
            ObjectNode m2 = Json.object();
            m2.put("applicant_id", id);
            m2.put("item_name", "입사 후 하고 싶은 일");
            m2.put("content", f[3] + "에서 얻은 경험을 양산 과제에 적용해 보고 싶습니다.");
            out.get(ExpKinds.MOTIVATION).add(m2);

            // 첨부파일(원본의 이름과 크기. 글은 openAttachment 가 준다)
            for (String[] doc : docs(i)) {
                ObjectNode d = Json.object();
                d.put("applicant_id", id);
                d.put("seq", Integer.parseInt(doc[0]));
                d.put("doc_type", doc[1]);
                d.put("file_name", id + "_" + doc[1] + "." + doc[2]);
                d.put("file_key", id + "/" + doc[0]);
                d.put("file_size", 180000 + ((i * 7919 + Integer.parseInt(doc[0]) * 331) % 900000));
                out.get(ExpKinds.ATTACHMENT).add(d);
            }
        }
        out.get(ExpKinds.INTERVIEW).addAll(interviewRows(n));
        return out;
    }

    private static ObjectNode education(String id, int seq, String level, int y0, int y1, boolean last, int i, String[] f, boolean lab,
            boolean integrated) {
        ObjectNode e = Json.object();
        e.put("applicant_id", id);
        e.put("seq", seq);
        e.put("edu_level", level);
        e.put("is_final_education", last ? "Y" : "N");
        e.put("is_integrated_phd", integrated ? "Y" : "N");
        e.put("school_name", SCHOOLS[(i + seq) % SCHOOLS.length]);
        e.put("school_location", "");
        e.put("major_field", f[0]);
        e.put("major_name", f[1]);
        e.put("admission_date", ymd(y0, 3, 1));
        e.put("graduation_date", ymd(y1, 2, 20));
        e.put("graduation_status", "졸업");
        e.put("advisor", "");
        e.put("lab_name", lab ? f[2] + " 연구실" : "");
        return e;
    }

    private static List<ObjectNode> workRows(int i) {
        List<ObjectNode> rows = new ArrayList<ObjectNode>();
        String[] f = field(i);
        int n = works(i);
        // 달 수로 센다(0 = 0년 1월). 입사한 달에서 재직 기간만큼 지난 달에 퇴사하고, 두 달 뒤에 다음 회사에 들어간다
        int at = (2012 + (i % 5)) * 12 + (i % 12);
        for (int k = 0; k < n; k++) {
            boolean last = k == n - 1;
            int months = i % 3 == 0 ? 10 + ((i + k) % 9) : 30 + ((i + k) % 24);
            ObjectNode w = Json.object();
            w.put("applicant_id", applicantId(i));
            w.put("seq", k + 1);
            w.put("company_name", COMPANIES[(i + k * 3) % COMPANIES.length]);
            w.put("is_employed", last ? "Y" : "N");
            w.put("join_date", ymd(at / 12, (at % 12) + 1, 1));
            if (last) {
                w.putNull("leave_date");
            } else {
                w.put("leave_date", ymd((at + months) / 12, ((at + months) % 12) + 1, 28));
            }
            w.put("is_main_career", last ? "Y" : "N");
            w.put("job_title", TITLES[(i + k) % TITLES.length]);
            w.put("job_duty", f[2]);
            w.put("work_country", "대한민국");
            w.put("responsibilities", f[2] + " 업무에서 " + TASKS[(i + k) % TASKS.length] + "을(를) 맡았습니다.");
            rows.add(w);
            at += months + 2;
        }
        return rows;
    }

    /** 그 지원자의 첨부파일: [순번, 문서 종류, 확장자]. 일곱에 한 명은 글이 거의 없는 그림 파일, 열한 명에 한 명은 추출할 수 없는 형식의 파일이 있다. */
    private static List<String[]> docs(int i) {
        List<String[]> docs = new ArrayList<String[]>();
        String t = type(i);
        docs.add(new String[] { "1", "이력서", i % 4 == 3 ? "jpg" : i % 4 == 1 ? "pdf" : "docx" });
        if (hasWork(t)) {
            docs.add(new String[] { String.valueOf(docs.size() + 1), "경력기술서", i % 3 == 0 ? "pptx" : i % 3 == 1 ? "pdf" : "docx" });
        }
        if (hasPhd(t)) {
            docs.add(new String[] { String.valueOf(docs.size() + 1), "연구실적", i % 2 == 1 ? "pdf" : "pptx" });
        }
        if (i % 7 == 3) {
            docs.add(new String[] { String.valueOf(docs.size() + 1), "포트폴리오", "png" });
        }
        if (i % 11 == 5) {
            docs.add(new String[] { String.valueOf(docs.size() + 1), "자기소개", "hwp" });
        }
        return docs;
    }

    @Override
    public AttachmentFile openAttachment(String fileKey) {
        // 견본의 원본 파일 키는 "지원자ID/순번"이다
        int slash = fileKey == null ? -1 : fileKey.lastIndexOf('/');
        String applicantId = slash < 0 ? "" : fileKey.substring(0, slash);
        int i;
        int seq;
        try {
            seq = Integer.parseInt(fileKey.substring(slash + 1));
            i = Integer.parseInt(applicantId.substring(applicantId.length() - 4)) - 1;
        } catch (RuntimeException e) {
            return null;
        }
        if (i < 0 || i >= count() || !applicantId(i).equals(applicantId)) {
            return null;
        }
        for (String[] doc : docs(i)) {
            if (Integer.parseInt(doc[0]) == seq) {
                // 견본의 원본은 "제대로 뽑혔을 때의 글" 그대로다(저장소에 두었다가 다시 추출할 때 그 글을 읽는다)
                String text = text(i, doc[1]);
                return new AttachmentFile(applicantId + "_" + doc[1] + "." + doc[2], text.getBytes(java.nio.charset.StandardCharsets.UTF_8), text);
            }
        }
        return null;
    }

    /** 견본 문서의 "제대로 뽑혔을 때의 글". 이름 같은 값은 넣지 않는다. */
    private static String text(int i, String docType) {
        String[] f = field(i);
        String t = type(i);
        StringBuilder sb = new StringBuilder();
        if ("이력서".equals(docType)) {
            sb.append("이 력 서\n지원 부서: ").append(dept(i)[1]).append(" · 지원 직무: ").append(f[2]).append("\n\n[학력]\n");
            sb.append(f[1]).append(" 학사 졸업").append(hasMaster(t) ? " · " + f[1] + " 석사 졸업" : "").append(hasPhd(t) ? " · " + f[1] + " 박사 졸업" : "");
            sb.append("\n\n[경력]\n");
            List<ObjectNode> works = workRows(i);
            if (works.isEmpty()) {
                sb.append("근무경력 없음. 학위 과정에서 연구 과제를 수행했습니다.\n");
            }
            for (ObjectNode w : works) {
                sb.append(w.get("company_name").asText()).append(' ').append(w.get("job_title").asText()).append(" (")
                        .append(w.get("join_date").asText().substring(0, 7)).append(" ~ ")
                        .append(w.get("leave_date").isNull() ? "재직 중" : w.get("leave_date").asText().substring(0, 7)).append(") ")
                        .append(w.get("job_duty").asText()).append('\n');
            }
            sb.append("\n[보유 기술]\n").append(f[2]).append(" 실무, 데이터 분석과 보고서 작성, 유관 부서 협업");
        } else if ("경력기술서".equals(docType)) {
            sb.append("경 력 기 술 서\n").append(f[2]).append("\n\n");
            int k = 0;
            for (ObjectNode w : workRows(i)) {
                sb.append(++k).append(". ").append(w.get("company_name").asText()).append("\n- 맡은 일: ")
                        .append(w.get("responsibilities").asText()).append("\n- 과제: ").append(f[3]).append(" 관련 과제에서 측정과 분석을 맡았습니다.\n\n");
            }
        } else if ("연구실적".equals(docType)) {
            sb.append("연 구 실 적\n").append(f[1]).append("\n\n[학위 논문] ").append(f[3]).append("\n[학술지] ").append(f[3])
                    .append("에 관한 실험 결과 (제1저자)\n\n연구에서 맡은 부분: 실험 설계, 측정 장비 구성, 결과 분석과 논문 작성");
        } else if ("포트폴리오".equals(docType)) {
            // 그림으로만 된 문서: 글자가 거의 없다
            sb.append("포트폴리오 (그림 12장)");
        } else {
            sb.append("자기소개\n").append(f[2]).append(" 직무에 지원한 이유와 앞으로의 계획을 적었습니다.");
        }
        return sb.toString().trim();
    }

    private List<ObjectNode> interviewRows(int n) {
        List<ObjectNode> rows = new ArrayList<ObjectNode>();
        boolean demo = props.getFake().isDemoInterviewers();
        // 시연 면접: 사용자 시드의 면접위원 셋이 함께 들어가는 기술면접 한 건을 오늘, 지금의 조금 뒤에 둔다(면접은 면접일에만 시작할 수 있다).
        // 지원자는 일정이 없는 지원자 가운데 첫 사람(열다섯 번째)이다. 지원자가 그보다 적으면 두지 않는다
        int demoStart = -1;
        if (demo && n > 14) {
            LocalDateTime now = Times.now();
            demoStart = Math.min(22 * 60 + 50, ((now.getHour() * 60 + now.getMinute() + 30 + 9) / 10) * 10);
            ArrayNode members = Json.array();
            for (String[] d : DEMO) {
                members.add(interviewer(d[1], d[2], d[3], d[4]));
            }
            rows.add(interview(14, "JOB", Times.today(), hm(demoStart), hm(demoStart + 60), "A동 304호", members));
        }
        int idx = -1;
        for (int i = 0; i < n; i++) {
            if (i % 15 == 14) {
                continue; // 일정이 아직 없는 지원자
            }
            idx++;
            int di = idx % DAY_OFFSETS.length;
            int si = (idx / DAY_OFFSETS.length) % SLOTS.length;
            LocalDate date = bizDay(DAY_OFFSETS[di]);
            int deptIdx = (i * 5) % DEPARTMENTS.length;
            int slotMin = minutes(SLOTS[si]);
            boolean hitsDemo = demoStart >= 0 && DAY_OFFSETS[di] == 0 && slotMin < demoStart + 60 && slotMin + 60 > demoStart;
            ArrayNode job = Json.array();
            for (int k = 0; k < 3; k++) {
                String[] seat = null;
                if (demo && !hitsDemo) {
                    for (int d = 0; d < DEMO.length; d++) {
                        if (Integer.parseInt(DEMO[d][0]) == k && contains(DEMO_SLOTS[d], si)) {
                            seat = DEMO[d];
                            break;
                        }
                    }
                }
                if (seat != null) {
                    job.add(interviewer(seat[1], seat[2], seat[3], seat[4]));
                } else {
                    int m = (deptIdx * 3 + k) % JOB_INTERVIEWERS.length;
                    job.add(interviewer("K" + (2001 + m), JOB_INTERVIEWERS[m], dept(i)[1], "K" + (2001 + m)));
                }
            }
            rows.add(interview(i, "JOB", date, SLOTS[si], plusHour(SLOTS[si]), "A동 30" + ((di % 3) + 1) + "호", job));
            String slot2 = SLOTS[(si + 2) % SLOTS.length];
            ArrayNode exec = Json.array();
            for (int k = 0; k < 3; k++) {
                int m = (di + k * 2) % EXEC_INTERVIEWERS.length;
                exec.add(interviewer("K" + (1001 + m), EXEC_INTERVIEWERS[m][0], EXEC_INTERVIEWERS[m][1], "K" + (1001 + m)));
            }
            rows.add(interview(i, "PERSONALITY", date, slot2, plusHour(slot2), "B동 50" + ((di % 2) + 1) + "호", exec));
        }
        return rows;
    }

    private static ObjectNode interview(int i, String type, LocalDate date, String start, String end, String room, ArrayNode interviewers) {
        ObjectNode r = Json.object();
        r.put("interview_id", String.format("IV-%04d-%s", Integer.valueOf(i + 1), "JOB".equals(type) ? "J" : "P"));
        r.put("applicant_id", applicantId(i));
        r.put("interview_type", type);
        r.put("interview_date", date.toString());
        r.put("start_time", start);
        r.put("end_time", end);
        r.put("room_name", room);
        r.set("interviewers", interviewers);
        return r;
    }

    /** 견본 면접위원. 서버는 knox_id 를 사람 ID 로 쓰고 employee_no 는 읽지 않는다(2026-12-18). 사내 뷰처럼 사번 자리에는 지어낸 숫자를 둔다. */
    private static ObjectNode interviewer(String id, String name, String dept, String knoxId) {
        ObjectNode o = Json.object();
        o.put("employee_no", "9" + id.substring(1));
        o.put("name", name);
        o.put("dept_name", dept);
        o.put("knox_id", knoxId);
        return o;
    }

    private static boolean contains(int[] values, int v) {
        for (int x : values) {
            if (x == v) {
                return true;
            }
        }
        return false;
    }

    private static int minutes(String hm) {
        return Integer.parseInt(hm.substring(0, 2)) * 60 + Integer.parseInt(hm.substring(3, 5));
    }

    private static String hm(int min) {
        return String.format("%02d:%02d", Integer.valueOf(min / 60), Integer.valueOf(min % 60));
    }

    private static String plusHour(String hm) {
        return hm(minutes(hm) + 60);
    }
}
