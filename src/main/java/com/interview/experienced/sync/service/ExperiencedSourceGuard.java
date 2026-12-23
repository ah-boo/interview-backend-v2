package com.interview.experienced.sync.service;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.PostConstruct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 시작할 때 경력의 지원자 정보 · 면접 일정(app.experienced.source)과 첨부파일 글자 추출(app.experienced.extractor)이
 * 지어낸 견본(fake. 설정이 없어도 fake)인지 본다(2026-12-06. 사람 정보의 user.service.PersonDirectoryGuard 와 같은 기준).
 * 견본으로 뜨면 지어낸 지원자 · 면접 일정이 운영 DB 에 들어가고, 첨부파일의 글이 견본의 글로 바뀐다.
 * <ul>
 * <li>prod: 뜨지 않는다. 가져오는 곳을 채용 시스템의 뷰(app.experienced.source=view. {@link ViewExperiencedSource})로, 추출기를 실제 것으로 바꾼다.</li>
 * <li>dev: 뜬다. 사내 구현이 아직 없어 dev 서버를 막지 않고, 시작할 때 경고를 남긴다.</li>
 * <li>local(테스트 포함): 견본이 정상이다.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class ExperiencedSourceGuard {

    private static final Logger log = LoggerFactory.getLogger(ExperiencedSourceGuard.class);

    static final String FAKE = "fake";

    private final Environment env;

    @PostConstruct
    public void check() {
        if (env.acceptsProfiles(Profiles.of("local"))) {
            return;
        }
        List<String> fakes = new ArrayList<String>();
        if (FAKE.equalsIgnoreCase(env.getProperty("app.experienced.source", FAKE).trim())) {
            fakes.add("지원자 정보 · 면접 일정(app.experienced.source=fake)");
        }
        if (FAKE.equalsIgnoreCase(env.getProperty("app.experienced.extractor", FAKE).trim())) {
            fakes.add("첨부파일 글자 추출(app.experienced.extractor=fake)");
        }
        if (fakes.isEmpty()) {
            return;
        }
        if (env.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("prod 에서는 경력의 " + String.join(", ", fakes) + " 을 지어낸 견본으로 둘 수 없습니다. "
                    + "채용 시스템을 읽는 ExperiencedSource 와 실제 AttachmentExtractor 구현을 붙이고 설정을 그 값으로 바꿔 주세요.");
        }
        log.warn("경력의 {} 이 지어낸 견본입니다. 지어낸 지원자 · 면접 일정과 견본의 글이 쓰입니다. 사내 구현을 붙이기 전까지만 이렇게 둡니다.",
                String.join(", ", fakes));
    }
}
