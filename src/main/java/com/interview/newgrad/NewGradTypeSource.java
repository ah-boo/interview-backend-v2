package com.interview.newgrad;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.interview.code.CodeService;
import com.interview.code.CommonCode;

/**
 * 신입 유형을 코드 그룹 APPLICANT_TYPE 에서 읽어 {@link NewGradTypes} 에 준다(추가 내용 1 이 NEW_GRAD 인 코드, 코드 그룹의 순서대로).
 * 쓰지 않는 코드도 읽는다(이미 올린 지원자의 유형을 보여야 한다. 에이전트 관리의 유형과 같다).
 */
@Component
class NewGradTypeSource implements NewGradTypes.Source {

    private static final String NEW_GRAD = "NEW_GRAD";

    private final CodeService codeService;

    NewGradTypeSource(CodeService codeService) {
        this.codeService = codeService;
        NewGradTypes.source(this);
    }

    @Override
    public List<String[]> newGradTypes() {
        List<String[]> list = new ArrayList<String[]>();
        for (CommonCode c : codeService.codesOrEmpty(CodeService.APPLICANT_TYPE)) {
            if (NEW_GRAD.equals(c.getExtra1())) {
                list.add(new String[] { c.getCode(), c.getName() == null ? c.getCode() : c.getName() });
            }
        }
        return list;
    }

    /** 새 채용 시즌에 고를 수 있는 신입 유형인가: 코드 그룹 APPLICANT_TYPE 의 신입 코드이고 사용 중이다. */
    boolean selectable(String code) {
        if (code == null) {
            return false;
        }
        for (CommonCode c : codeService.enabledCodes(CodeService.APPLICANT_TYPE)) {
            if (NEW_GRAD.equals(c.getExtra1()) && c.getCode().equals(code)) {
                return true;
            }
        }
        return false;
    }
}
