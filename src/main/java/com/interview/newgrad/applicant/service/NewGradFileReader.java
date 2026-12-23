package com.interview.newgrad.applicant.service;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.Getter;

/**
 * 올린 신입 파일을 줄의 목록으로 바꾸는 곳의 교체 지점. 저장 · 다시 올리기 규칙 · 조 계산은 모두 이 뒤(서비스)에 있다.
 * 지금 구현은 {@link ExcelNewGradFileReader} 하나다(엑셀의 첫 행 = 열 이름, 열 표는 newgrad-columns.yml).
 * 고객 양식이 정해져 읽는 방식이 달라지면 새 클래스를 만들고 그 클래스를 빈으로 등록한다(이 인터페이스의 구현은 하나만 뜬다).
 */
public interface NewGradFileReader {

    /**
     * @param kind 파일의 종류(NewGradKinds 의 키)
     * @throws com.interview.common.ApiException 파일을 읽을 수 없거나 꼭 있어야 하는 열이 없을 때(400)
     */
    Result read(String kind, InputStream input);

    @Getter
    class Result {
        /** 줄마다 { 키: 값 }. 블라인드 열의 값은 들어 있지 않다. */
        private final List<ObjectNode> rows;
        /** 파일에 있었지만 읽지 않은 블라인드 항목의 이름. */
        private final List<String> blinded;

        /** rows 와 같은 순서로, 그 줄이 파일의 몇 행이었는지(오류 글에 쓴다). 구현이 주지 않으면 빈 목록. */
        private final List<Integer> lines;

        public Result(List<ObjectNode> rows, List<String> blinded) {
            this(rows, blinded, null);
        }

        public Result(List<ObjectNode> rows, List<String> blinded, List<Integer> lines) {
            this.rows = rows;
            this.blinded = blinded == null ? new ArrayList<String>() : blinded;
            this.lines = lines == null ? new ArrayList<Integer>() : lines;
        }
    }
}
