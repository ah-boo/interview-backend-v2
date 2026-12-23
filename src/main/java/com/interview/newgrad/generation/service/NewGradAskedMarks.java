package com.interview.newgrad.generation.service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.newgrad.generation.entity.NewGradQuestionAskedMark;
import com.interview.newgrad.generation.repository.NewGradQuestionAskedMarkRepository;
import com.interview.newgrad.my.service.NewGradMyService;

import lombok.RequiredArgsConstructor;

/**
 * 신입 조 면접의 "물었음" 표시를 읽고 쓴다(표 `ITV_NEW_QST_ASK`. 면접위원마다 따로).
 * 표시를 끄면 줄을 실제로 지운다(새 DB 구상 3.5절의 예외). 어느 질문에 표시할 수 있는지는 부르는 쪽({@link NewGradMyService})이 본다.
 */
@Component
@RequiredArgsConstructor
public class NewGradAskedMarks {

    private final NewGradQuestionAskedMarkRepository repository;

    /** 그 질문들 가운데 그 면접위원이 표시해 둔 질문의 ID. */
    @Transactional(readOnly = true)
    public Set<String> marked(String employeeNo, Collection<String> questionIds) {
        Set<String> out = new HashSet<String>();
        if (employeeNo == null) {
            return out;
        }
        for (List<String> chunk : Chunks.of(questionIds)) {
            for (NewGradQuestionAskedMark m : repository.findByUserIdAndQuestionIdIn(employeeNo, chunk)) {
                out.add(m.getQuestionId());
            }
        }
        return out;
    }

    /** on 의 질문에는 표시를 하고(이미 있으면 그대로), off 의 질문에서는 표시를 지운다. */
    @Transactional
    public void change(String employeeNo, Collection<String> on, Collection<String> off) {
        drop(employeeNo, off);
        Set<String> have = marked(employeeNo, on);
        LocalDateTime now = Times.now();
        for (String questionId : new HashSet<String>(on)) {
            if (have.contains(questionId)) {
                continue;
            }
            NewGradQuestionAskedMark m = new NewGradQuestionAskedMark();
            m.setQuestionId(questionId);
            m.setUserId(employeeNo);
            m.stamp(employeeNo, now);
            m.setFresh(true);
            repository.save(m);
        }
    }

    /** 그 질문들에 한 그 면접위원의 표시를 지운다(표시를 끌 때). */
    @Transactional
    public void drop(String employeeNo, Collection<String> questionIds) {
        if (employeeNo == null) {
            return;
        }
        for (List<String> chunk : Chunks.of(questionIds)) {
            repository.deleteAll(repository.findByUserIdAndQuestionIdIn(employeeNo, chunk));
        }
    }
}
