package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;

/** 여러 응답이 같이 쓰는 작은 모양. */
final class ExpViews {

    private ExpViews() {
    }

    static String iso(LocalDateTime at) {
        return at == null ? null : Times.toOffset(at).toString();
    }

    /** 가져온 줄의 날짜("YYYY-MM-DD")와 시각("HH:mm")을 합친다. 모양이 틀리면 null. */
    static LocalDateTime at(String date, String time) {
        try {
            return LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time.length() == 5 ? time + ":00" : time));
        } catch (DateTimeParseException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** { applicantId, name, applicantType, applyDeptCode, applyDeptName } */
    static ObjectNode applicantRef(ExpStore.Snapshot data, String applicantId) {
        ObjectNode a = data.applicant(applicantId);
        ObjectNode o = Json.object();
        o.put("applicantId", applicantId);
        o.put("name", s(a, "name"));
        if (a == null || s(a, "career_type").isEmpty()) {
            o.putNull("applicantType");
        } else {
            o.put("applicantType", s(a, "career_type"));
        }
        o.put("applyDeptCode", s(a, "apply_dept_code"));
        o.put("applyDeptName", s(a, "apply_dept_name"));
        return o;
    }

    /** 지원자 목록의 한 줄(질문 · 첨부파일 요약은 부르는 쪽이 붙인다). */
    static ObjectNode applicantRow(ExpStore.Snapshot data, ObjectNode r) {
        String id = s(r, "applicant_id");
        ObjectNode o = Json.object();
        o.put("closed", data.closed(id));
        o.put("lastInterviewDate", data.lastInterviewDate(id));
        o.put("applicantId", id);
        o.put("name", s(r, "name"));
        o.put("applicantType", s(r, "career_type"));
        o.put("applyDeptCode", s(r, "apply_dept_code"));
        o.put("applyDeptName", s(r, "apply_dept_name"));
        List<ObjectNode> edus = data.of(ExpKinds.EDUCATION, id);
        ObjectNode last = null;
        for (ObjectNode e : edus) {
            if ("Y".equalsIgnoreCase(s(e, "is_final_education"))) {
                last = e;
                break;
            }
        }
        if (last == null && !edus.isEmpty()) {
            last = edus.get(edus.size() - 1);
        }
        if (last == null) {
            o.set("finalEducation", NullNode.getInstance());
        } else {
            ObjectNode f = o.putObject("finalEducation");
            f.put("level", s(last, "edu_level"));
            f.put("majorName", s(last, "major_name"));
            f.put("integratedPhd", "Y".equalsIgnoreCase(s(last, "is_integrated_phd")));
        }
        List<ObjectNode> works = data.of(ExpKinds.WORK, id);
        ObjectNode main = mainCareer(works);
        if (main == null) {
            o.set("mainCareer", NullNode.getInstance());
        } else {
            ObjectNode m = o.putObject("mainCareer");
            m.put("companyName", s(main, "company_name"));
            m.put("jobDuty", s(main, "job_duty"));
            m.put("employed", "Y".equalsIgnoreCase(s(main, "is_employed")));
        }
        ObjectNode counts = o.putObject("counts");
        counts.put("education", edus.size());
        counts.put("work", works.size());
        counts.put("research", data.of(ExpKinds.RESEARCH, id).size());
        counts.put("certificate", data.of(ExpKinds.CERT, id).size());
        counts.put("activity", data.of(ExpKinds.ACTIVITY, id).size());
        counts.put("attachment", data.of(ExpKinds.ATTACHMENT, id).size());
        return o;
    }

    /** 대표 경력: is_main_career 가 Y인 줄, 없으면 마지막 줄. 근무경력이 없으면 null. */
    static ObjectNode mainCareer(List<ObjectNode> works) {
        for (ObjectNode w : works) {
            if ("Y".equalsIgnoreCase(s(w, "is_main_career"))) {
                return w;
            }
        }
        return works.isEmpty() ? null : works.get(works.size() - 1);
    }

    /** 가져온 기록 { at, by, applicants, added, interviews, kept }. 가져온 적이 없으면 JSON null. */
    static JsonNode sync(ExpSyncLog log) {
        if (log == null) {
            return NullNode.getInstance();
        }
        ObjectNode o = Json.object();
        o.put("at", iso(log.getSyncedAt()));
        o.put("by", log.getSyncedBy() == null ? "" : log.getSyncedBy());
        o.put("applicants", log.getApplicants());
        o.put("added", log.getAdded());
        o.put("interviews", log.getInterviews());
        o.put("kept", log.getKept());
        return o;
    }
}
