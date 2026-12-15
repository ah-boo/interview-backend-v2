package com.interview.persona;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 페르소나의 목록 · 관리 규칙과 "이 면접에 적용되는 페르소나" 고르기(API 명세 2.12, 2026-12-04 새 목업으로 · 2026-12-05 새 DB 구상으로 바꿈).
 *
 * 규칙:
 * - 필수: 이름(20자까지), 설명(120자까지), 배지 색, 면접 스타일. 이름은 겹칠 수 없다.
 * - 고를 수 있는 배지 색은 enum {@link BadgeColor} 다(2026-12-15. API 명세 2.12).
 * - 지우면 줄을 지우지 않고 지움 표시를 한다. 지운 것은 목록 · 고르기 · 이름 중복 검사에서 모두 빠진다(없는 것과 같다).
 * - 어느 페르소나든 지울 수 있다(2026-12-15 부터. 앞에는 면접위원이 이 페르소나로 질문을 다시 만들었으면 PERSONA_IN_USE 로 막았다. 면접위원 묶음을 신입 · 경력 모두 없앴다).
 *   지운 페르소나의 페르소나 묶음은 남지만 칩에 나오지 않는다(칩은 사용 중인 페르소나만).
 * - 사용 중인 페르소나를 하나 이상 남길 필요는 없다(PERSONA_LAST_ONE · PERSONA_BUILT_IN 은 없앴다).
 * - 사용 중인 페르소나는 다섯까지다(2026-12-15. 12/14 설계 3-2-4. 사용 중인 페르소나마다 페르소나 묶음을 미리 만든다). 이미 다섯이면:
 *   더하기 · 글 칸 고치기(name 을 보낸 PATCH)는 막지 않고 사용만 꺼 둔다(화면이 응답의 enabled 를 보고 알린다).
 *   스위치로 켜기({ enabled: true } 만 보낸 PATCH)는 409 PERSONA_LIMIT. 두 관리자가 같은 때 켜는 것까지 막지는 않는다(잠그지 않는다).
 * - 글 칸을 고칠 때 화면이 읽은 updatedAt 을 보내면 지금 값과 견준다. 다르면 409 PERSONA_CHANGED(2026-12-15).
 */
@Service
@RequiredArgsConstructor
public class PersonaService {

    public static final String DEFAULT_LENGTH = "MEDIUM";
    private static final List<String> LENGTHS = Arrays.asList("SHORT", "MEDIUM", "LONG");
    static final int NAME_MAX = 20;
    static final int DESCRIPTION_MAX = 120;
    /** 사용 중인 페르소나의 최대 수(API 명세 2.12). */
    static final int ENABLED_MAX = 5;
    private static final int TEXT_MAX = 1000;

    private final PersonaRepository repository;

    @Transactional(readOnly = true)
    public List<Persona> list() {
        return repository.findByDeletedFalseOrderByCreatedAtAscIdAsc();
    }

    /** 지우지 않은 페르소나 하나. 없거나 지웠으면 404. */
    @Transactional(readOnly = true)
    public Persona get(String id) {
        return repository.findById(id == null ? "" : id).filter(p -> !p.isDeleted())
                .orElseThrow(() -> ApiException.notFound("PERSONA_NOT_FOUND", "페르소나를 찾을 수 없습니다."));
    }

    /** 면접에 고를 수 있는(쓰는) 페르소나인지 확인하고 돌려준다. */
    @Transactional(readOnly = true)
    public Persona requireAvailable(String id) {
        Persona persona = get(id);
        if (!persona.isEnabled()) {
            throw ApiException.badRequest("PERSONA_NOT_AVAILABLE", "쓰지 않는 페르소나입니다. 다른 페르소나를 골라 주세요.");
        }
        return persona;
    }

    /** 고를 수 있는 배지 색, 순서대로. */
    public List<BadgeColor> badgeColors() {
        return Arrays.asList(BadgeColor.values());
    }

    /** 새로 만들 때 미리 골라 둘 색: 고를 수 있는 색 가운데 지우지 않은 페르소나 수 번째(끝나면 처음부터). 고를 색이 없으면 null. */
    @Transactional(readOnly = true)
    public String nextTone() {
        List<BadgeColor> colors = badgeColors();
        return colors.isEmpty() ? null : colors.get((int) (repository.countByDeletedFalse() % colors.size())).getCode();
    }

    @Transactional
    public Persona create(PersonaDtos.SaveRequest request, CurrentUser user) {
        Persona p = new Persona();
        applyText(p, request, null);
        p.setTone(requireTone(request.getTone()));
        // 사용 중이 이미 다섯이면 막지 않고 꺼 둔다
        p.setEnabled(!Boolean.FALSE.equals(request.getEnabled()) && hasRoomToEnable());
        p.setDeleted(false);
        p.setCreatedAt(Times.now());
        p.setCreatedBy(who(user));
        p.setUpdatedAt(p.getCreatedAt());
        p.setUpdatedBy(p.getCreatedBy());
        return flushName(p);
    }

    /**
     * {@code enabled} 만 보내면 사용만 바꾼다. {@code name} 을 보내면 글 칸과 색을 모두 바꾼다(POST 와 같은 검사).
     * 색을 빼거나 지금 색과 같으면 색은 검사하지 않고 그대로 둔다(그 색의 사용이 꺼졌어도 그대로 쓴다).
     */
    @Transactional
    public Persona patch(String id, PersonaDtos.SaveRequest request, CurrentUser user) {
        Persona p = get(id);
        if (request.getName() != null) {
            if (request.getUpdatedAt() != null && !request.getUpdatedAt().isEqual(Times.toOffset(p.getUpdatedAt()))) {
                throw ApiException.conflict("PERSONA_CHANGED", "다른 사람이 이 페르소나를 먼저 고쳤습니다. 창을 닫고 다시 열어 주세요.");
            }
            applyText(p, request, id);
            String tone = request.getTone();
            if (tone != null && !tone.trim().equals(p.getTone())) {
                p.setTone(requireTone(tone));
            }
        }
        if (request.getEnabled() != null) {
            boolean turningOn = request.getEnabled() && !p.isEnabled();
            if (turningOn && !hasRoomToEnable()) {
                if (request.getName() == null) { // 스위치로 켜기
                    throw ApiException.conflict("PERSONA_LIMIT", "사용 중인 페르소나는 다섯 개까지입니다. 다른 페르소나의 사용을 먼저 꺼 주세요.");
                }
                // 수정 창에서 켜고 저장: 글 칸은 저장하고 사용은 꺼 둔다
            } else {
                p.setEnabled(request.getEnabled());
            }
        }
        touch(p, user);
        return flushName(p);
    }

    /**
     * 바로 DB 에 쓴다. 같은 이름을 동시에 저장해 이름 유니크 인덱스(설계의 `persona_persona_name_unique`. 이 표의 하나뿐인 유니크)에 걸리면
     * 미리 검사했을 때와 같은 409 PERSONA_NAME_TAKEN 으로 답한다. 로컬 H2 에는 그 인덱스가 없어 미리 하는 검사만 있다.
     */
    private Persona flushName(Persona p) {
        try {
            return repository.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("PERSONA_NAME_TAKEN", "같은 이름의 페르소나가 이미 있습니다.");
        }
    }

    @Transactional
    public void delete(String id, CurrentUser user) {
        Persona p = get(id);
        // 줄을 지우지 않고 지움 표시를 한다. 지운 사람 · 때는 수정아이디 · 수정일에 남는다.
        p.setDeleted(true);
        touch(p, user);
        repository.save(p);
    }

    /** 지금의 페르소나 목록으로 "면접에 적용되는 페르소나"를 고르는 도우미. 목록을 한 번만 읽어 여러 면접에 쓴다. */
    @Transactional(readOnly = true)
    public Resolver resolver() {
        return new Resolver(repository.findByDeletedFalseOrderByCreatedAtAscIdAsc());
    }

    /** 표가 비어 있으면(지운 줄도 없으면) 견본 다섯 가지를 넣는다. 넣었으면 true. 관리자가 모두 지운 뒤에는 다시 넣지 않는다. */
    @Transactional
    public boolean insertDefaultsIfEmpty() {
        if (repository.count() > 0) {
            return false;
        }
        repository.saveAll(PersonaDefaults.create());
        return true;
    }

    private void applyText(Persona p, PersonaDtos.SaveRequest r, String selfId) {
        String name = trim(r.getName());
        if (name == null) {
            throw ApiException.badRequest("PERSONA_NAME_REQUIRED", "페르소나명을 적어 주세요.");
        }
        String description = trim(r.getDescription());
        if (description == null) {
            throw ApiException.badRequest("PERSONA_DESCRIPTION_REQUIRED", "설명을 적어 주세요.");
        }
        String style = trim(r.getInterviewStyle());
        if (style == null) {
            throw ApiException.badRequest("PERSONA_STYLE_REQUIRED", "면접 스타일을 적어 주세요.");
        }
        maxLength(name, NAME_MAX, "페르소나명은");
        maxLength(description, DESCRIPTION_MAX, "설명은");
        maxLength(style, TEXT_MAX, "면접 스타일은");
        String guide = trim(r.getFollowUpGuide());
        String guard = trim(r.getGuard());
        maxLength(guide, TEXT_MAX, "꼬리 질문 가이드는");
        maxLength(guard, TEXT_MAX, "지침은");
        for (Persona other : repository.findByNameAndDeletedFalse(name)) {
            if (!other.getId().equals(selfId)) {
                throw ApiException.conflict("PERSONA_NAME_TAKEN", "같은 이름의 페르소나가 이미 있습니다.");
            }
        }
        p.setName(name);
        p.setDescription(description);
        p.setInterviewStyle(style);
        p.setQuestionLength(LENGTHS.contains(r.getQuestionLength()) ? r.getQuestionLength() : DEFAULT_LENGTH);
        p.setFollowUpGuide(guide);
        p.setGuard(guard);
    }

    /** 하나를 더 켜도 사용 중인 페르소나가 다섯을 넘지 않는가. */
    private boolean hasRoomToEnable() {
        return repository.countByDeletedFalseAndEnabledTrue() < ENABLED_MAX;
    }

    /** 새로 고른 색은 배지 색 목록에 있어야 한다. */
    private String requireTone(String tone) {
        String code = trim(tone);
        if (code != null) {
            for (BadgeColor color : badgeColors()) {
                if (color.getCode().equals(code)) {
                    return code;
                }
            }
        }
        throw ApiException.badRequest("BADGE_COLOR_INVALID", "쓸 수 없는 배지 색입니다.");
    }

    private static void touch(Persona p, CurrentUser user) {
        p.setUpdatedAt(Times.now());
        p.setUpdatedBy(who(user));
    }

    /** 등록아이디 · 수정아이디에 적을 사번. 사람이 아니면 SYSTEM. */
    private static String who(CurrentUser user) {
        return user == null || user.getEmployeeNo() == null ? Persona.SYSTEM : user.getEmployeeNo();
    }

    /** 앞뒤 공백을 떼고, 비어 있으면 null(Oracle 에서 빈 문자열은 NULL 이다). */
    private static String trim(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private static void maxLength(String value, int max, String subject) {
        if (value != null && value.length() > max) {
            throw ApiException.badRequest("TEXT_TOO_LONG", subject + " " + max + "자까지 적을 수 있습니다.");
        }
    }

    /**
     * 면접에 적용되는 페르소나를 고른다(면접에 고르기 2.5. 질문 다시 만들기 작업 때 정리한다).
     * - 고른 것이 있고 쓰는 중이면 그것.
     * - 고른 것이 꺼졌으면 기본 선택. 다만 방이 LIVE·ENDED 이면(locked) 꺼졌어도 고른 것 그대로.
     * - 고른 것이 없으면(또는 지워졌으면) 기본 선택.
     * 기본 선택: 쓰는 것 가운데 만든 순서가 가장 앞선 것. 없으면 null.
     */
    public static class Resolver {

        private final List<Persona> all;

        Resolver(List<Persona> all) {
            this.all = new ArrayList<Persona>(all);
        }

        public Persona resolve(String chosenId, boolean locked) {
            if (chosenId != null) {
                for (Persona p : all) {
                    if (p.getId().equals(chosenId) && (p.isEnabled() || locked)) {
                        return p;
                    }
                }
            }
            return defaultChoice();
        }

        public Persona defaultChoice() {
            for (Persona p : all) {
                if (p.isEnabled()) {
                    return p;
                }
            }
            return null;
        }
    }
}
