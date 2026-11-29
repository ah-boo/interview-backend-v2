package com.interview.adminstats;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import com.interview.evaluation.EvalCriterion;
import com.interview.interview.Interview;
import com.interview.interview.InterviewType;
import com.interview.recruitment.Track;

/**
 * 평가 항목을 묶는 키(2026-11-29 검토).
 * 평가 항목은 (구분, 면접 종류, 코드)마다 하나라서 같은 코드가 면접 종류마다 다른 항목일 수 있다
 * (예: COMMUNICATION 이 직무에서는 "전달력", 인성에서는 "소통"). 코드만으로 묶으면 두 항목의 점수가 한 줄로 합쳐진다.
 * 키는 "코드 + 탭 + 구분/면접 종류" 이다. 탭은 코드에 쓰이는 어떤 글자보다 앞서므로 키 순서가 곧 코드 순서다.
 */
final class CriterionKeys {

    private static final char SEP = '\t';

    private CriterionKeys() {
    }

    static String key(String code, Track track, InterviewType type) {
        return code + SEP + track + "/" + type;
    }

    /** 그 면접에서 매긴 항목의 키. 면접을 모르면 구분 · 면접 종류 자리가 null 이다. */
    static String key(String code, Interview interview) {
        return interview == null ? key(code, null, null) : key(code, interview.getTrack(), interview.getType());
    }

    static String codeOf(String key) {
        return key.substring(0, key.indexOf(SEP));
    }

    /** 키 → 항목 이름. codeOnly 에는 코드 → 먼저 나온 이름을 채운다(그 구분 · 면접 종류에 항목이 없을 때 쓴다). */
    static Map<String, String> names(Iterable<EvalCriterion> criteria, Map<String, String> codeOnly) {
        Map<String, String> names = new HashMap<String, String>();
        for (EvalCriterion c : criteria) {
            names.put(key(c.getCode(), c.getTrack(), c.getInterviewType()), c.getName());
            if (!codeOnly.containsKey(c.getCode())) {
                codeOnly.put(c.getCode(), c.getName());
            }
        }
        return names;
    }

    /**
     * 화면에 보일 이름. 같은 코드가 여러 줄로 나올 때만(allKeys 안에 코드가 같은 다른 키가 있을 때만)
     * 이름 뒤에 달라지는 쪽을 붙인다: "전달력 (직무)", "소통 (인성)". 한 줄뿐이면 이름 그대로다.
     */
    static String displayName(String key, Map<String, String> names, Map<String, String> codeOnly, Collection<String> allKeys) {
        String code = codeOf(key);
        String name = names.containsKey(key) ? names.get(key) : codeOnly.get(code);
        String[] kind = kindOf(key);
        boolean trackDiffers = false;
        boolean typeDiffers = false;
        for (String other : allKeys) {
            if (other.equals(key) || !codeOf(other).equals(code)) {
                continue;
            }
            String[] otherKind = kindOf(other);
            trackDiffers = trackDiffers || !otherKind[0].equals(kind[0]);
            typeDiffers = typeDiffers || !otherKind[1].equals(kind[1]);
        }
        if (!trackDiffers && !typeDiffers) {
            return name;
        }
        String suffix = "";
        if (trackDiffers) {
            suffix = trackLabel(kind[0]);
        }
        if (typeDiffers) {
            suffix = suffix.isEmpty() ? typeLabel(kind[1]) : suffix + " · " + typeLabel(kind[1]);
        }
        return (name == null ? code : name) + " (" + suffix + ")";
    }

    /** [구분, 면접 종류] (enum 이름 그대로). */
    private static String[] kindOf(String key) {
        String kind = key.substring(key.indexOf(SEP) + 1);
        int slash = kind.indexOf('/');
        return new String[] { kind.substring(0, slash), kind.substring(slash + 1) };
    }

    private static String trackLabel(String track) {
        if (Track.NEW_GRAD.name().equals(track)) {
            return "신입";
        }
        return Track.EXPERIENCED.name().equals(track) ? "경력" : track;
    }

    private static String typeLabel(String type) {
        if (InterviewType.JOB.name().equals(type)) {
            return "직무";
        }
        return InterviewType.PERSONALITY.name().equals(type) ? "인성" : type;
    }
}
