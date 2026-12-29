package com.interview.agentconfig.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;

/**
 * 질문 유형의 대상 조건에서 고를 수 있는 "지원자 정보"와 그 항목. 표로 두지 않고 서버 코드가 준다(`agent-db.md` 2절 7번).
 * 지원자 정보 = 올린(가져온) 표, 항목 = 그 표의 칸이다. key 는 표 · 칸의 이름, name 은 화면에 보이는 한글 이름.
 * 목록에 없는 것(고를 수 없다): 연결용 키(접수번호 · 지원자ID · 순서), 사람을 가리는 값(이름 · 생년월일 · 성별), 유형(에이전트가 유형마다 따로 있다),
 * 관리용 값, 블라인드 항목(국적 · 학교 지역 등. 저장하지도 AI 에 주지도 않는다), 병역(2026-12-15 부터 저장만 하고 AI 에는 주지 않는다),
 * 지역이 드러나는 값(경력의 학교 소재지, 신입의 근무처 소재지 · 자격 응시장소)과 자격 취득번호(2026-12-16), 학교명(2026-12-23).
 * Agent 로 가는 지원자 프로필도 이 목록으로 만든다({@link #profile}): 여기에 있는 항목은 같은 이름으로 간다. 목록만 더하고 값을 빠뜨리는 일이 없게 한 곳에 둔다.
 * 글은 프런트엔드 모의 서버(src/mocks/applicant-sources.js)와 같다.
 */
public final class ApplicantSources {

    /** 시스템 계산 묶음의 키와 이름. 여러 줄의 날짜를 이어 계산하는 값은 AI 가 자주 틀려 서버가 계산해 넣는 자리다. */
    static final String CALC_KEY = "calc";
    static final String CALC_NAME = "시스템 계산";
    /** 시스템 계산 값이 0 일 때 싣는 말. */
    static final String NONE = "없음";

    private static final Pattern TOKEN = Pattern.compile("「([^」.]+)\\.([^」]+)」");
    private static final Pattern DATE = Pattern.compile("년월|일자|일$|_시작|_종료");
    private static final Pattern NUM = Pattern.compile("학점|점수|만점|학년|년도|등급점수");
    /** 값이 Y · N 인 항목. AI 가 "재직여부는 N입니다"처럼 그대로 옮겨서 사람 말로 바꿔 싣는다. */
    private static final Pattern YES_NO = Pattern.compile("여부$|^(?:대표경력|석박사통합|최종학력)$");
    private static final Pattern CODE = Pattern.compile("여부|구분|유형|등급|학력$|계열|학기|최종학력|대표경력|석박사통합|성적");

    /** 시스템 계산 항목의 이름(값은 {@link ApplicantMonths} 가 계산한다). */
    public static final String CALC_GAP = "최대 공백 기간(개월)";
    public static final String CALC_SINCE_GRADUATION = "졸업 후 경과(개월)";
    public static final String CALC_CAREER = "총 경력(개월)";

    private static final String[][] NEW_GRAD = {
            { "applicant", "기본사항", "one", "apply_division:지원부문", "job_group:그룹직군", "job_category:지원직군", "major_field:전공계열",
                    "hobby_skill:취미및특기", "respected_person:존경인물", "respected_reason:존경이유", "test_type:검사유형",
                    "final_education:최종학력", "apply_education:지원학력", "main_activities:주요활동사항" },
            { "applicant_education", "학력사항", "many", "edu_level:학력", "admission_ym:입학년월", "graduation_ym:졸업년월",
                    "graduation_status:졸업여부", "is_apply_education:지원학력여부", "major_field:전공계열",
                    "major_name:전공명", "college_name:단과대학", "gpa_max:만점학점", "gpa_earned:취득학점", "gpa_converted:환산학점",
                    "academic_note:학업과정중특이사항", "grad_detail_major:석사이상세부전공", "grad_thesis_title:석사이상논문명", "advisor:지도교수" },
            { "applicant_course", "입력과목", "many", "grade_year:학년", "course_year:수강년도", "semester:학기", "course_type:구분",
                    "course_name:전공과목명", "credit:이수학점", "grade:성적", "remark:비고", "major_field:전공계열",
                    "major_name:전공" },
            { "applicant_certificate", "어학및자격사항", "many", "category:구분값", "cert_name:자격종류", "cert_grade:자격등급",
                    "score:자격취득점수", "max_score:자격만점", "acquired_date:취득일자" },
            { "applicant_award", "수상경력", "many", "award_type:구분", "award_ym:수상년월", "award_name:수상명", "award_org:수상단체",
                    "award_detail:수상상세설명" },
            { "applicant_activity", "대내외활동", "many", "category:구분", "activity_type:활동구분", "start_ym:시작년월", "end_ym:종료년월",
                    "activity_name:활동명", "activity_detail:활동상세설명" },
            { "applicant_career", "경력사항", "many", "company_name:근무처", "department:부서명", "position:직위", "job_duty:직무",
                    "is_intern:인턴여부", "career_detail:경력상세설명" },
            { "applicant_essay", "에세이", "one", "essay_topic1:에세이주제1", "essay1:에세이1", "essay_topic2:에세이주제2", "essay2:에세이2",
                    "essay_topic3:에세이주제3", "essay3:에세이3", "essay_topic4:에세이주제4", "essay4:에세이4" } };

    private static final String[][] EXPERIENCED = {
            { "exp_applicant", "지원자 기본", "one", "sourcing_channel:발굴경로", "apply_dept_name:지원부서명" },
            { "exp_education", "학력", "many", "edu_level:구분", "is_final_education:최종학력", "is_integrated_phd:석박사통합",
                    "major_field:전공계열", "major_name:전공", "admission_date:입학일",
                    "graduation_date:졸업일", "graduation_status:졸업여부", "advisor:지도교수", "lab_name:연구실" },
            { "exp_work_career", "근무경력", "many", "company_name:기업명", "is_employed:재직여부", "join_date:입사일", "leave_date:퇴사일",
                    "is_main_career:대표경력", "job_title:직책", "job_duty:직무", "work_country:근무국가", "responsibilities:담당업무" },
            { "exp_research_career", "연구경력", "many", "research_org:연구기관", "start_date:시작일", "end_date:종료일",
                    "research_title:연구제목", "research_detail:연구내용" },
            { "exp_language_cert", "어학자격", "many", "category:구분", "cert_name:종류", "language:언어", "grade_score:등급점수" },
            { "exp_activity", "면담/지원활동", "many", "activity_type:활동구분", "activity_name:활동명", "start_date:활동기간_시작",
                    "end_date:활동기간_종료", "activity_detail:활동내용" },
            { "exp_attachment", "첨부파일", "many", "doc_type:문서유형", "content:내용" } };

    /** 시스템 계산 항목: { 이름, 도움말 }. 구분마다 쓸 수 있는 것이 다르다(신입은 경력 기간이 없다). */
    private static final String[][] CALC_NEW_GRAD = {
            { CALC_GAP, "학업 · 군 복무 · 경력 사이의 가장 긴 빈 기간. 서버가 미리 계산해 넣습니다" },
            { CALC_SINCE_GRADUATION, "최종 졸업 연월부터 질문을 만드는 날까지의 개월 수(졸업예정이면 없음). 서버가 미리 계산해 넣습니다" } };
    private static final String[][] CALC_EXPERIENCED = {
            { CALC_CAREER, "근무경력의 재직 기간을 모두 더한 값. 서버가 미리 계산해 넣습니다" },
            { CALC_GAP, "학업 · 군 복무 · 근무 · 연구 사이의 가장 긴 빈 기간. 서버가 미리 계산해 넣습니다" },
            { CALC_SINCE_GRADUATION, "최종 졸업일부터 질문을 만드는 날까지의 개월 수(졸업예정이면 없음). 서버가 미리 계산해 넣습니다" } };

    private ApplicantSources() {
    }

    /** 그 구분의 에이전트가 대상 조건에서 고를 수 있는 지원자 정보와 항목. 마지막 묶음이 시스템 계산이다. */
    public static List<AgentConfigDtos.ApplicantSourceDto> of(Track track) {
        List<AgentConfigDtos.ApplicantSourceDto> list = new ArrayList<AgentConfigDtos.ApplicantSourceDto>();
        for (String[] source : track == Track.EXPERIENCED ? EXPERIENCED : NEW_GRAD) {
            List<AgentConfigDtos.ApplicantFieldDto> fields = new ArrayList<AgentConfigDtos.ApplicantFieldDto>();
            for (int i = 3; i < source.length; i++) {
                int colon = source[i].indexOf(':');
                String name = source[i].substring(colon + 1);
                fields.add(new AgentConfigDtos.ApplicantFieldDto(source[i].substring(0, colon), name, typeOf(name), ""));
            }
            list.add(new AgentConfigDtos.ApplicantSourceDto(source[0], source[1], source[2], true, fields));
        }
        List<AgentConfigDtos.ApplicantFieldDto> calc = new ArrayList<AgentConfigDtos.ApplicantFieldDto>();
        for (String[] c : track == Track.EXPERIENCED ? CALC_EXPERIENCED : CALC_NEW_GRAD) {
            calc.add(new AgentConfigDtos.ApplicantFieldDto(c[0], c[0], "calc", c[1]));
        }
        list.add(new AgentConfigDtos.ApplicantSourceDto(CALC_KEY, CALC_NAME, "calc", true, calc));
        return list;
    }

    /**
     * Agent 로 가는 지원자 프로필(API 명세 4.1 의 candidate.profile). 대상 조건의 「지원자 정보.항목」과 같은 이름으로 싣는다.
     * 이 목록에 있는 항목만 가므로 이름 · 번호 · 학교명 · 블라인드 · 병역은 줄에 있어도 가지 않는다. 비어 있는 항목과 줄이 없는 지원자 정보는 싣지 않는다.
     * rowsOf: 지원자 정보의 키 → 그 지원자의 줄, calc: 시스템 계산 이름 → 개월 수(null 이면 계산할 수 없는 것이라 싣지 않는다. 0 은 "없음"으로, 12 이상은 "11년 8개월"로 싣는다).
     */
    public static Map<String, Object> profile(Track track, Function<String, List<ObjectNode>> rowsOf, Map<String, Integer> calc) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (AgentConfigDtos.ApplicantSourceDto source : of(track)) {
            if (CALC_KEY.equals(source.getKey())) {
                Map<String, Object> values = new LinkedHashMap<String, Object>();
                for (AgentConfigDtos.ApplicantFieldDto field : source.getFields()) {
                    Integer months = calc.get(field.getKey());
                    // 0 은 "없음"으로 싣는다: 숫자 0 은 AI 가 "공백 0개월"이라 옮겨 날짜와 맞지 않는다고 쓰고,
                    // 아예 빼면 계산하지 못한 것과 구분되지 않아 AI 가 날짜로 직접 센다(보내지 않는 병역 기간을 공백으로 본다)
                    if (months != null) {
                        values.put(field.getName(), months == 0 ? NONE : months < 12 ? (Object) months : years(months));
                    }
                }
                if (!values.isEmpty()) {
                    out.put(source.getName(), values);
                }
                continue;
            }
            List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
            for (ObjectNode row : rowsOf.apply(source.getKey())) {
                Map<String, Object> values = valuesOf(source, row);
                if (!values.isEmpty()) {
                    list.add(values);
                }
            }
            if (!list.isEmpty()) {
                out.put(source.getName(), "one".equals(source.getRows()) ? list.get(0) : list);
            }
        }
        return out;
    }

    private static Map<String, Object> valuesOf(AgentConfigDtos.ApplicantSourceDto source, ObjectNode row) {
        Map<String, Object> values = new LinkedHashMap<String, Object>();
        for (AgentConfigDtos.ApplicantFieldDto field : source.getFields()) {
            JsonNode v = row.get(field.getKey());
            String text = v == null || v.isNull() ? "" : v.asText().trim();
            // 자격의 점수 · 만점 0 은 점수가 없는 자격이다
            boolean noScore = field.getKey().endsWith("score") && text.matches("0(\\.0*)?");
            if (!text.isEmpty() && !noScore) {
                values.put(field.getName(), words(field.getName(), text));
            }
        }
        return values;
    }

    /** 140 → "11년 8개월". AI 에게 나누게 하면 틀릴 수 있고, 숫자를 남기면 "140개월"로 옮긴다. */
    static String years(int months) {
        return months / 12 + "년" + (months % 12 == 0 ? "" : " " + months % 12 + "개월");
    }

    /** Y · N 을 사람 말로. Y · N 이 아닌 값("졸업", "학사")은 그대로다. */
    static String words(String name, String text) {
        if (!YES_NO.matcher(name).find() || !text.matches("[YyNn]")) {
            return text;
        }
        boolean yes = "Y".equalsIgnoreCase(text);
        return "재직여부".equals(name) ? (yes ? "재직 중" : "퇴사") : (yes ? "예" : "아니오");
    }

    /** 대상 조건 글에 든 「지원자 정보.항목」 가운데 이 구분에서 고를 수 있는 것을 나온 순서대로(같은 것은 한 번) 꺼낸다. */
    public static List<Token> tokens(String rule, Track track) {
        List<AgentConfigDtos.ApplicantSourceDto> sources = of(track);
        List<Token> out = new ArrayList<Token>();
        Matcher m = TOKEN.matcher(rule == null ? "" : rule);
        while (m.find()) {
            Token token = find(sources, m.group(1), m.group(2));
            if (token != null && !out.contains(token)) {
                out.add(token);
            }
        }
        return out;
    }

    /** 이 구분에서 고를 수 있는 모든 항목(시스템 계산은 뺀다). 대상 조건 글에 항목이 하나도 없을 때 판단에 쓴다. */
    static List<Token> all(Track track) {
        List<Token> out = new ArrayList<Token>();
        for (AgentConfigDtos.ApplicantSourceDto source : of(track)) {
            if (!CALC_KEY.equals(source.getKey())) {
                for (AgentConfigDtos.ApplicantFieldDto field : source.getFields()) {
                    out.add(new Token(source.getKey(), field.getKey(), source.getName(), field.getName()));
                }
            }
        }
        return out;
    }

    private static Token find(List<AgentConfigDtos.ApplicantSourceDto> sources, String sourceName, String fieldName) {
        for (AgentConfigDtos.ApplicantSourceDto source : sources) {
            if (source.getName().equals(sourceName)) {
                for (AgentConfigDtos.ApplicantFieldDto field : source.getFields()) {
                    if (field.getName().equals(fieldName)) {
                        return new Token(source.getKey(), field.getKey(), sourceName, fieldName);
                    }
                }
            }
        }
        return null;
    }

    /** 항목의 값 종류. 지금은 이름으로 짐작한다(모의 서버와 같다). 칸의 형식이 정해지면 그것으로 바꾼다. */
    private static String typeOf(String name) {
        if (DATE.matcher(name).find()) {
            return "date";
        }
        if (NUM.matcher(name).find()) {
            return "num";
        }
        return CODE.matcher(name).find() ? "code" : "text";
    }

    /** 대상 조건 글의 항목 하나: 표의 키 · 칸의 키와 화면 이름. */
    static final class Token {
        final String source;
        final String field;
        final String sourceName;
        final String fieldName;

        Token(String source, String field, String sourceName, String fieldName) {
            this.source = source;
            this.field = field;
            this.sourceName = sourceName;
            this.fieldName = fieldName;
        }

        boolean isCalc() {
            return CALC_KEY.equals(source);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Token && ((Token) o).source.equals(source) && ((Token) o).field.equals(field);
        }

        @Override
        public int hashCode() {
            return source.hashCode() * 31 + field.hashCode();
        }
    }
}
