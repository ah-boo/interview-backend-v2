package com.interview.memo;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.interview.InterviewAccess;

import lombok.RequiredArgsConstructor;

/**
 * 면접 방의 내 메모. 면접위원마다 따로 저장하고 적은 사람만 본다.
 * 내가 배정된 면접이 아니면 404 MY_INTERVIEW_NOT_FOUND 다. 관리자도 배정되지 않았으면 같다(화면의 가짜 서버와 같게: 남의 메모를 볼 길이 없다).
 */
@Service
@RequiredArgsConstructor
public class MyMemoService {

    private final MyMemoRepository memoRepository;
    private final InterviewAccess interviewAccess;
    private final MemoProperties props;

    @Transactional(readOnly = true)
    public MyMemoDto get(Long interviewId, CurrentUser user) {
        requireMine(interviewId, user);
        MyMemo memo = memoRepository.findByInterviewIdAndUserId(interviewId, user.getId()).orElse(null);
        return memo == null ? MyMemoDto.empty() : MyMemoDto.from(memo);
    }

    /** 보낸 글을 그대로 저장한다(앞뒤 공백도 둔다). app.memo.max-length 를 넘는 부분은 자른다. */
    @Transactional
    public MyMemoDto save(Long interviewId, JsonNode body, CurrentUser user) {
        requireMine(interviewId, user);
        String text = text(body);
        if (text.length() > props.getMaxLength()) {
            text = text.substring(0, props.getMaxLength());
        }
        MyMemo memo = memoRepository.findByInterviewIdAndUserId(interviewId, user.getId()).orElse(null);
        if (memo == null) {
            memo = new MyMemo();
            memo.setInterviewId(interviewId);
            memo.setUserId(user.getId());
        }
        memo.setMemo(text.isEmpty() ? null : text);
        memo.setSavedAt(Times.now());
        return MyMemoDto.from(memoRepository.save(memo));
    }

    private void requireMine(Long interviewId, CurrentUser user) {
        if (!interviewAccess.isAssigned(interviewId, user.getId())) {
            throw ApiException.notFound("MY_INTERVIEW_NOT_FOUND", "내가 면접위원인 면접이 아닙니다.");
        }
    }

    private static String text(JsonNode body) {
        JsonNode node = body == null ? null : body.get("memo");
        return node == null || node.isNull() || !node.isValueNode() ? "" : node.asText("");
    }
}
