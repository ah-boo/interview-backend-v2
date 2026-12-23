package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.newgrad.applicant.entity.NewGradApplicant;
import com.interview.newgrad.applicant.entity.NewGradApplicantBasic;
import com.interview.newgrad.applicant.entity.NewGradApplicantEducation;
import com.interview.newgrad.applicant.repository.NewGradApplicantBasicRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantEducationRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantRepository;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.newgrad.season.service.NewGradSeasonInitializer;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 채용 시즌(API 명세 10.4)과 시즌마다 줄 단위로 두는 지원자 정보(새 DB 구상의 표 9개).
 * 시즌을 만들고 마감 · 지우기, 시즌끼리 지원자가 섞이지 않는 것, 기본사항 먼저, 마감한 시즌, 순서 번호 · 년월 · 여부 맞추기를 본다.
 * 이 테스트가 만든 시즌은 끝날 때 지운다(지움 표시). 접수번호는 SE- 로 시작한다.
 */
class NewGradSeasonTest extends ApiTestSupport {

    private static final String SEASONS = "/api/v1/new-grad/seasons";
    private static final String[] BASIC = { "접수번호", "이름", "유형", "지원부문", "지원직군", "전공계열", "지원회사명", "채용년도", "희망직군1", "병역사항", "학교지역" };
    private static final String[] EDUCATION = { "접수번호", "순서", "학력", "입학년월", "졸업년월", "학교명", "지원학력여부", "만점학점", "취득학점", "학교지역" };

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    @Autowired
    private NewGradSeasonInitializer initializer;
    @Autowired
    private NewGradRecruitmentRepository recruitmentRepository;
    @Autowired
    private NewGradApplicantBasicRepository basicRepository;
    @Autowired
    private NewGradApplicantRepository applicantRepository;
    @Autowired
    private NewGradApplicantEducationRepository educationRepository;
    private Map<String, List<ObjectNode>> rowsBefore;
    private final List<String> made = new ArrayList<String>();

    @BeforeEach
    void setAsideApplicantRows() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void putApplicantRowsBack() throws Exception {
        String admin = login("E1001");
        for (String id : made) {
            api(HttpMethod.DELETE, admin, SEASONS + "/" + id, null);
        }
        made.clear();
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    /** 시즌에는 유형이 없다(2026-12-21. 등록 팝업에서 뺐다). 이름만 받고, applicantType 을 보내도 읽지 않는다. */
    @Test
    void seasonIsCreatedWithoutType() throws Exception {
        String admin = login("E1001");
        JsonNode plain = create(admin, "시즌유형 없음").expect(201).json;
        made.add(plain.get("id").asText());
        assertThat(plain.has("applicantType")).isFalse();

        JsonNode sent = create(admin, "시즌유형 보냄", "CAREER").expect(201).json;
        made.add(sent.get("id").asText());
        assertThat(sent.has("applicantType")).as("보낸 유형은 읽지 않는다").isFalse();
        assertThat(apiGet(admin, SEASONS + "/" + sent.get("id").asText()).expect(200).json.has("applicantType")).isFalse();
    }

    /** 이름을 바꾸거나 지운 기본 시즌은 서버가 다시 떠도 되살아나지 않는다(2026-12-23). */
    @Test
    void renamedOrDeletedDefaultSeasonDoesNotComeBack() throws Exception {
        NewGradRecruitment season = rowSeasons.defaultSeason();
        String name = season.getName();
        try {
            season.setName("시즌검증 이름 바꿈");
            season = recruitmentRepository.saveAndFlush(season);
            initializer.run(null);
            assertThat(rowSeasons.findDefault()).as("이름을 바꾼 뒤").isNull();
            season.setName(name);
            season.setDeleted(true);
            season = recruitmentRepository.saveAndFlush(season);
            initializer.run(null);
            assertThat(rowSeasons.findDefault()).as("지운 뒤").isNull();
        } finally {
            season.setName(name);
            season.setDeleted(false);
            recruitmentRepository.saveAndFlush(season);
        }
    }

    @Test
    void seasonIsCreatedListedClosedAndDeleted() throws Exception {
        String admin = login("E1001");
        // 입력 검사
        assertThat(create(admin, "").expect(400).json.get("code").asText()).isEqualTo("SEASON_NAME_REQUIRED");
        assertThat(create(admin, repeat("가", 61)).expect(400).json.get("code").asText()).isEqualTo("SEASON_NAME_TOO_LONG");

        JsonNode season = create(admin, "시즌검증 2027 상반기").expect(201).json;
        String id = season.get("id").asText();
        made.add(id);
        assertThat(id).matches("NGR[0-9]{16}");
        assertThat(season.get("status").asText()).as("만들면 준비 중").isEqualTo("READY");
        assertThat(season.get("statusName").asText()).isEqualTo("면접 준비");
        assertThat(season.has("year") || season.has("half")).as("연도 · 반기는 2026-12-15 에 없앴다").isFalse();
        assertThat(season.has("applicantType")).as("시즌의 유형은 2026-12-21 에 없앴다").isFalse();
        assertThat(season.get("createdBy").asText()).as("사번으로 찾은 이름").isEqualTo("김서연");
        assertThat(season.get("applicants").asInt()).isZero();
        assertThat(season.get("interviewStartDate").isNull()).isTrue();
        assertThat(season.get("interviewEndDate").isNull()).isTrue();
        assertThat(season.get("listUntil").isNull()).isTrue();
        // 같은 이름은 받지 않는다
        assertThat(create(admin, "시즌검증 2027 상반기").expect(409).json.get("code").asText()).isEqualTo("SEASON_NAME_TAKEN");

        JsonNode items = apiGet(admin, SEASONS).expect(200).json.get("items");
        assertThat(find(items, "id", id)).isNotNull();
        assertThat(find(items, "name", "2026년 하반기 신입 채용")).as("기본 시즌은 서버가 뜰 때 만들어진다").isNotNull();
        assertThat(apiGet(admin, SEASONS + "/" + id).expect(200).json.get("name").asText()).isEqualTo("시즌검증 2027 상반기");
        assertThat(apiGet(admin, SEASONS + "/NGR2000010100000000").expect(404).json.get("code").asText()).isEqualTo("SEASON_NOT_FOUND");

        // 지원자 파일을 올려도 상태는 그대로다(상태는 면접 날짜로만 바뀐다. 2026-12-15)
        uploadBasic(admin, id, new String[][] { { "SE-0001", "시즌하나", "공채", "가상사업부", "회로설계", "전기전자", "가상전자", "2027", "회로설계", "", "" } })
                .expect(200);
        JsonNode open = apiGet(admin, SEASONS + "/" + id).expect(200).json;
        assertThat(open.get("status").asText()).as("지원자 파일을 올려도 면접 일정이 없으면 면접 준비(2026-12-15)").isEqualTo("READY");
        assertThat(open.get("statusName").asText()).isEqualTo("면접 준비");
        assertThat(open.get("applicants").asInt()).isEqualTo(1);
        assertThat(open.get("applicantTypes").toString()).as("채용차수 열이 없으면 공채").isEqualTo("[\"OPEN\"]");

        // 마감: 보기만 된다. 다시 열기는 없다
        JsonNode closed = api(HttpMethod.POST, admin, SEASONS + "/" + id + "/close", null).expect(200).json;
        assertThat(closed.get("status").asText()).isEqualTo("CLOSED");
        assertThat(closed.get("autoClosed").asBoolean()).isFalse();
        assertThat(closed.get("interviewEndDate").isNull()).as("직접 마감해도 면접 날짜는 그대로다(2026-12-15)").isTrue();
        assertThat(closed.get("listUntil").asText()).as("마감일 + 30일")
                .isEqualTo(com.interview.common.Times.today().plusDays(30).toString());
        assertThat(api(HttpMethod.POST, admin, SEASONS + "/" + id + "/close", null).expect(409).json.get("code").asText())
                .isEqualTo("SEASON_ALREADY_CLOSED");
        assertThat(uploadBasic(admin, id, new String[][] { { "SE-0002", "시즌둘", "공채", "", "", "", "", "", "", "", "" } }).expect(409).json
                .get("code").asText()).isEqualTo("SEASON_CLOSED");
        assertThat(apiGet(admin, SEASONS + "/" + id + "/applicants").expect(200).json.get("total").asInt()).as("마감해도 보인다").isEqualTo(1);
        api(HttpMethod.POST, admin, SEASONS + "/" + id + "/reopen", null).expect(404);

        // 지우기: 지움 표시. 어느 경로로도 열리지 않고, 같은 이름을 다시 쓸 수 있다
        assertThat(api(HttpMethod.DELETE, admin, SEASONS + "/" + id, null).expect(200).json.get("id").asText()).isEqualTo(id);
        apiGet(admin, SEASONS + "/" + id).expect(404);
        apiGet(admin, SEASONS + "/" + id + "/applicants").expect(404);
        assertThat(find(apiGet(admin, SEASONS).expect(200).json.get("items"), "id", id)).isNull();
        JsonNode again = create(admin, "시즌검증 2027 상반기").expect(201).json;
        made.add(again.get("id").asText());

        // 관리자만 쓴다
        apiGet(login("E1002"), SEASONS).expect(403);
    }

    @Test
    void applicantsBelongToOneSeasonAndOtherPartsWaitForTheDefaultSeason() throws Exception {
        final String admin = login("E1001");
        String a = create(admin, "시즌검증 A").expect(201).json.get("id").asText();
        String b = create(admin, "시즌검증 B").expect(201).json.get("id").asText();
        made.add(a);
        made.add(b);

        // 어느 파일이든 먼저 올릴 수 있다(2026-12-14 "기본사항을 먼저 올린다"를 없앴다)
        uploadEducation(admin, a, new String[][] { { "SE-1001", "1", "학사", "2020-03", "2024-02", "한빛대학교", "Y", "4.5", "4.1", "" } }).expect(200);

        // 같은 접수번호가 두 시즌에 따로 들어간다
        uploadBasic(admin, a, new String[][] { { "SE-1001", "에이지원", "공채", "가상사업부", "회로설계", "전기전자", "가상전자", "2027", "회로설계", "", "" } })
                .expect(200);
        uploadBasic(admin, b, new String[][] { { "SE-1001", "비지원", "인턴", "견본사업부", "설비기술", "기계", "가상전자", "2027", "설비기술", "", "" },
                { "SE-1002", "비지원둘", "인턴", "견본사업부", "설비기술", "기계", "가상전자", "2027", "설비기술", "", "" } }).expect(200);
        JsonNode listA = apiGet(admin, SEASONS + "/" + a + "/applicants").expect(200).json;
        JsonNode listB = apiGet(admin, SEASONS + "/" + b + "/applicants").expect(200).json;
        assertThat(listA.get("total").asInt()).isEqualTo(1);
        assertThat(listB.get("total").asInt()).isEqualTo(2);
        assertThat(find(listA.get("items"), "applicantNo", "SE-1001").get("name").asText()).isEqualTo("에이지원");
        assertThat(find(listB.get("items"), "applicantNo", "SE-1001").get("name").asText()).isEqualTo("비지원");
        assertThat(find(listB.get("items"), "applicantNo", "SE-1001").get("applyDivision").asText()).isEqualTo("견본사업부");
        // 시즌 없는 경로는 기본 시즌이다: 이 지원자들이 없다
        assertThat(apiGet(admin, "/api/v1/new-grad/applicants?q=SE-10").expect(200).json.get("total").asInt()).isZero();
        assertThat(apiGet(admin, SEASONS + "/" + b + "/applicant-files").expect(200).json.get("applicantCount").asInt()).isEqualTo(2);

        // 질문 만들기도 시즌마다 따로다: 한 시즌에서 만들어도 접수번호가 같은 다른 시즌의 지원자는 만들기 전이다. 면접 일정도 시즌마다 따로 있다
        JsonNode one = find(listA.get("items"), "applicantNo", "SE-1001");
        assertThat(one.get("questions").get(0).get("status").asText()).isEqualTo("NONE");
        assertThat(one.get("lastInterviewDate").isNull()).isTrue();
        api(HttpMethod.POST, admin, SEASONS + "/" + a + "/applicants/SE-1001/questions/regenerate", "{}").expect(200);
        final String seasonA = a;
        await("그 시즌의 질문 만들기", new java.util.concurrent.Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "OK".equals(apiGet(admin, SEASONS + "/" + seasonA + "/applicants/SE-1001").json.path("questionState").asText());
            }
        });
        JsonNode madeA = apiGet(admin, SEASONS + "/" + a + "/applicants/SE-1001").expect(200).json;
        assertThat(madeA.get("interviews").get(0).get("questions").size()).isGreaterThan(0);
        assertThat(madeA.get("briefInfo").get("status").asText()).isEqualTo("SUCCEEDED");
        JsonNode otherB = apiGet(admin, SEASONS + "/" + b + "/applicants/SE-1001").expect(200).json;
        for (JsonNode set : otherB.get("interviews")) {
            assertThat(set.get("status").asText()).as("다른 시즌의 같은 접수번호").isEqualTo("NONE");
        }
        assertThat(otherB.get("briefInfo").get("status").asText()).isEqualTo("NONE");
        // 예약 · 질문 엑셀도 시즌마다 따로다
        assertThat(apiGet(admin, SEASONS + "/" + a + "/questions/regenerate-plan").expect(200).json.get("startAt").isNull()).isTrue();
        assertThat(apiGet(admin, SEASONS + "/" + a + "/questions/export?countOnly=Y").expect(200).json.get("applicants").asInt()).isEqualTo(1);
        assertThat(apiGet(admin, SEASONS + "/" + b + "/questions/export?countOnly=Y").expect(200).json.get("applicants").asInt()).isZero();
        assertThat(apiGet(admin, SEASONS + "/" + a + "/schedule").expect(200).json.get("items").size()).isZero();
        // 기본 시즌은 시즌 경로로도 열린다
        String defaultId = rowSeasons.defaultSeason().getId();
        apiGet(admin, SEASONS + "/" + defaultId + "/schedule").expect(200);
        assertThat(apiGet(admin, SEASONS + "/" + defaultId + "/applicants?q=SE-10").expect(200).json.get("total").asInt()).isZero();
    }

    /**
     * 지원자의 유형은 기본사항의 채용차수로 지원자마다 정한다(2026-12-21. 짝은 newgrad-columns.yml 의 round-types 예시 값).
     * 파일의 "유형" 열은 읽지 않는다. 공백은 떼고 보고, 짝이 없거나 빈 차수는 공채로 보며 그 수를 올리기 결과에 알린다.
     * 다시 올려 차수가 바뀌면 유형도 바뀐다.
     */
    @Test
    void applicantTypeComesFromRecruitmentRound() throws Exception {
        String admin = login("E1001");
        String id = create(admin, "시즌검증 채용차수 유형").expect(201).json.get("id").asText();
        made.add(id);
        String[] headers = { "접수번호", "이름", "유형", "채용차수" };
        JsonNode basic = uploadTo(admin, SEASONS + "/" + id + "/applicant-files", "기본사항.xlsx", sheet(headers, new String[][] {
                { "SE-3001", "차수인턴", "공채", "4" },
                { "SE-3002", "차수장학", "인턴", " 9 " },
                { "SE-3003", "차수공채", "장학생", "3" },
                { "SE-3004", "차수모름", "인턴", "10" },
                { "SE-3005", "차수없음", "장학생", "" } }), "table", "applicant").expect(200).json;
        assertThat(basic.get("rows").asInt()).isEqualTo(5);
        assertThat(basic.get("unmatchedRounds").asInt()).as("짝이 없는 차수와 빈 차수").isEqualTo(2);

        assertThat(typeOf(id, "SE-3001")).as("파일의 유형 열이 아니라 채용차수").isEqualTo("INTERN");
        assertThat(typeOf(id, "SE-3002")).as("공백은 떼고 비교한다").isEqualTo("SCHOLARSHIP");
        assertThat(typeOf(id, "SE-3003")).isEqualTo("OPEN");
        assertThat(typeOf(id, "SE-3004")).as("짝이 없으면 공채").isEqualTo("OPEN");
        assertThat(typeOf(id, "SE-3005")).as("비면 공채").isEqualTo("OPEN");

        JsonNode season = apiGet(admin, SEASONS + "/" + id).expect(200).json;
        assertThat(season.get("applicantTypes").toString()).as("지원자에 든 유형들(목록 순서)").isEqualTo("[\"OPEN\",\"INTERN\",\"SCHOLARSHIP\"]");
        assertThat(apiGet(admin, SEASONS + "/" + id + "/applicants?applicantType=OPEN").expect(200).json.get("total").asInt()).isEqualTo(3);
        JsonNode interns = apiGet(admin, SEASONS + "/" + id + "/applicants?applicantType=INTERN").expect(200).json;
        assertThat(interns.get("total").asInt()).isEqualTo(1);
        assertThat(interns.get("items").get(0).get("applicantType").asText()).isEqualTo("INTERN");

        // 다시 올려 차수가 바뀌면 유형도 바뀐다
        JsonNode again = uploadTo(admin, SEASONS + "/" + id + "/applicant-files", "기본사항.xlsx", sheet(headers, new String[][] {
                { "SE-3001", "차수인턴", "공채", "1" } }), "table", "applicant").expect(200).json;
        assertThat(again.get("unmatchedRounds").asInt()).isZero();
        assertThat(typeOf(id, "SE-3001")).isEqualTo("OPEN");
    }

    /** 그 시즌 지원자의 저장된 유형(지원자 표의 유형 칸). */
    private String typeOf(String seasonId, String applicantNo) {
        for (NewGradApplicant a : applicantRepository.findByRecruitmentIdAndDeletedFalse(seasonId)) {
            if (applicantNo.equals(a.getApplicantNumber())) {
                return a.getApplicantType();
            }
        }
        return null;
    }

    @Test
    void rowsAreStoredPerColumnWithSequenceYearMonthAndBlindValuesLeftOut() throws Exception {
        String admin = login("E1001");
        String id = create(admin, "시즌검증 줄").expect(201).json.get("id").asText();
        made.add(id);
        JsonNode basic = uploadBasic(admin, id, new String[][] {
                { "SE-2001", "줄하나", "장학생", "가상사업부", "회로설계", "전기전자", "가상전자", "2027", "공정설계", "병역값XQ", "지역값XQ" } }).expect(200).json;
        assertThat(basic.get("rows").asInt()).isEqualTo(1);
        assertThat(basic.has("applicantTypes")).isFalse();

        // 순서가 겹치거나 빈 줄은 다음 번호를 받는다. 년월은 YYYYMM 으로 저장하고 YYYY-MM 으로 돌려준다
        JsonNode edu = uploadEducation(admin, id, new String[][] { { "SE-2001", "1", "학사", "2020.3", "2024-02", "한빛대학교", "Y", "4.5", "4.12", "지역값XQ" },
                { "SE-2001", "1", "석사", "202403", "2026/02", "한빛대학교 대학원", "아니오", "4.5", "4.3", "" },
                { "SE-2001", "", "박사", "", "", "새솔대학교", "", "", "", "" } }).expect(200).json;
        assertThat(edu.get("rows").asInt()).isEqualTo(3);

        List<NewGradApplicantEducation> stored = new ArrayList<NewGradApplicantEducation>();
        for (NewGradApplicantEducation e : educationRepository.findByRecruitmentIdAndDeletedFalse(id)) {
            stored.add(e);
        }
        assertThat(stored).hasSize(3);
        List<Integer> sequences = new ArrayList<Integer>();
        for (NewGradApplicantEducation e : stored) {
            sequences.add(e.getSequenceNumber());
            assertThat(e.getCreatedBy()).as("등록아이디는 사번").isEqualTo("E1001");
            assertThat(e.getUpdatedBy()).isEqualTo("E1001");
        }
        assertThat(sequences).containsExactlyInAnyOrder(Integer.valueOf(1), Integer.valueOf(2), Integer.valueOf(3));
        NewGradApplicantEducation first = bySequence(stored, 1);
        assertThat(first.getAdmissionYearMonth()).isEqualTo("202003");
        assertThat(first.getGraduationYearMonth()).isEqualTo("202402");
        assertThat(first.getIsApplyEducation()).isEqualTo("Y");
        assertThat(first.getGradePointEarned().toPlainString()).isEqualTo("4.12");
        assertThat(bySequence(stored, 2).getIsApplyEducation()).isEqualTo("N");
        assertThat(bySequence(stored, 2).getGraduationYearMonth()).isEqualTo("202602");

        NewGradApplicantBasic row = basicRepository.findByRecruitmentIdAndDeletedFalse(id).get(0);
        assertThat(row.getMilitaryServiceStatus()).as("병역은 저장만 한다(2026-12-15 블라인드에서 뺐다)").isEqualTo("병역값XQ");
        assertThat(row.getDesiredJob1()).as("새 구상이 더 저장하기로 한 항목").isEqualTo("공정설계");
        assertThat(row.getMajorField()).isEqualTo("전기전자");

        // 팝업의 사전 리포트에는 저장한 년월이 YYYY-MM 으로 나오고, 블라인드 값과 병역(저장만 한다)은 어디에도 없다
        String detail = apiGet(admin, SEASONS + "/" + id + "/applicants/SE-2001").expect(200).text;
        assertThat(detail).contains("2020-03").doesNotContain("병역값XQ").doesNotContain("지역값XQ");
        assertThat(apiGet(admin, SEASONS + "/" + id + "/applicants/SE-2001").expect(200).json.get("applicant").get("counts").get("education")
                .asInt()).isEqualTo(3);

        // 자릿수를 넘는 숫자가 있으면 파일을 받지 않고, 앞의 줄은 그대로다
        JsonNode bad = uploadEducation(admin, id, new String[][] { { "SE-2001", "1", "학사", "2020-03", "2024-02", "한빛대학교", "Y", "100", "95", "" } })
                .expect(400).json;
        assertThat(bad.get("code").asText()).isEqualTo("VALUE_OUT_OF_RANGE");
        assertThat(bad.get("message").asText()).contains("2행").contains("만점학점").contains("100");
        assertThat(educationRepository.countByRecruitmentIdAndDeletedFalse(id)).isEqualTo(3L);

        // 기본사항에 없는 접수번호의 줄도 받아 두고 수를 알린다
        uploadEducation(admin, id, new String[][] { { "SE-2001", "1", "학사", "2020-03", "2024-02", "한빛대학교", "Y", "4.5", "4.1", "" },
                { "SE-2999", "1", "학사", "2020-03", "2024-02", "누리대학교", "Y", "4.5", "3.9", "" } }).expect(200);
        JsonNode files = apiGet(admin, SEASONS + "/" + id + "/applicant-files").expect(200).json;
        assertThat(files.get("orphanRows").asInt()).isEqualTo(1);
        JsonNode card = find(files.get("items"), "table", "applicant_education");
        assertThat(card.get("upload").get("uploadedAt").asText()).isNotEmpty();
        assertThat(card.get("upload").get("uploadedBy").asText()).isEqualTo("김서연");
        assertThat(find(files.get("items"), "table", "applicant_essay").get("upload").isNull()).as("올리지 않음").isTrue();
    }

    // ---- 도우미 ----

    private Result create(String token, String name) throws Exception {
        return create(token, name, null);
    }

    private Result create(String token, String name, String applicantType) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("name", name);
        if (applicantType != null) {
            body.put("applicantType", applicantType);
        }
        return api(HttpMethod.POST, token, SEASONS, body.toString());
    }

    private Result uploadBasic(String token, String seasonId, String[][] rows) throws Exception {
        return uploadTo(token, SEASONS + "/" + seasonId + "/applicant-files", "기본사항.xlsx", sheet(BASIC, rows), "table", "applicant");
    }

    private Result uploadEducation(String token, String seasonId, String[][] rows) throws Exception {
        return uploadTo(token, SEASONS + "/" + seasonId + "/applicant-files", "학력사항.xlsx", sheet(EDUCATION, rows), "table",
                "applicant_education");
    }

    private static NewGradApplicantEducation bySequence(List<NewGradApplicantEducation> rows, int sequence) {
        for (NewGradApplicantEducation e : rows) {
            if (e.getSequenceNumber().intValue() == sequence) {
                return e;
            }
        }
        throw new AssertionError("순서 번호가 없는 줄: " + sequence);
    }

    private static JsonNode find(JsonNode items, String key, String value) {
        for (JsonNode item : items) {
            if (value.equals(item.path(key).asText())) {
                return item;
            }
        }
        return null;
    }

    private static String repeat(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(s);
        }
        return sb.toString();
    }

    private static byte[] sheet(String[] headers, String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
