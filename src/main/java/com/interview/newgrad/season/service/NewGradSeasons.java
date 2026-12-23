package com.interview.newgrad.season.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Component;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.newgrad.common.service.NewGradProperties;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;

import lombok.RequiredArgsConstructor;

/**
 * 채용 시즌을 찾고 검사한다(신입의 다른 코드가 함께 쓴다). 화면에 보일 모습은 {@link NewGradSeasonService} 가 만든다.
 *
 * <p><b>기본 시즌(옮기는 동안만)</b>: 시즌 없는 경로(`/api/v1/new-grad/…`)와 아직 시즌을 고르지 않는 것
 * (면접위원 화면의 앞 판 경로)은 이름이 `app.new-grad.default-season-name` 인 시즌 하나를 쓴다.
 * 서버가 뜰 때 없으면 만든다. 프런트와 면접위원 화면이 시즌을 고르게 바뀌면 없앤다.
 */
@Component
@RequiredArgsConstructor
public class NewGradSeasons {

    private final NewGradRecruitmentRepository repository;
    private final NewGradProperties props;

    /** 지우지 않은 시즌. 없으면 404 SEASON_NOT_FOUND. */
    public NewGradRecruitment require(String id) {
        NewGradRecruitment season = id == null ? null : repository.findByIdAndDeletedFalse(id).orElse(null);
        if (season == null) {
            throw ApiException.notFound("SEASON_NOT_FOUND", "채용 시즌을 찾을 수 없습니다. 지워졌을 수 있습니다. 목록을 새로 읽어 주세요.");
        }
        return season;
    }

    /** 경로의 시즌. 시즌 없는 경로(id 가 null)면 기본 시즌이다. */
    public NewGradRecruitment resolve(String id) {
        return id == null ? defaultSeason() : require(id);
    }

    /** 내용을 바꿀 수 있는 시즌(마감이면 409 SEASON_CLOSED). */
    public NewGradRecruitment writable(String id) {
        NewGradRecruitment season = resolve(id);
        if (season.isClosed()) {
            throw ApiException.conflict("SEASON_CLOSED", "마감한 채용 시즌입니다. 보기만 할 수 있습니다.");
        }
        return season;
    }

    /** 지우지 않은 시즌. 없으면 null. */
    public NewGradRecruitment find(String id) {
        return id == null ? null : repository.findByIdAndDeletedFalse(id).orElse(null);
    }

    public boolean isDefault(NewGradRecruitment season) {
        return season != null && props.getDefaultSeasonName().equals(season.getName());
    }

    /** 기본 시즌. 없으면(지웠으면) 404 SEASON_NOT_FOUND. 서버가 다시 뜰 때 새로 만들어진다. */
    public NewGradRecruitment defaultSeason() {
        NewGradRecruitment season = findDefault();
        if (season == null) {
            throw ApiException.notFound("SEASON_NOT_FOUND", "기본 채용 시즌을 찾을 수 없습니다. 채용 시즌 목록에서 시즌을 골라 주세요.");
        }
        return season;
    }

    /** 기본 시즌. 없으면 null. */
    public NewGradRecruitment findDefault() {
        List<NewGradRecruitment> found = repository.findByNameAndDeletedFalse(props.getDefaultSeasonName());
        return found.isEmpty() ? null : found.get(0);
    }

    /** 기본 시즌이 없으면 만든다(서버가 뜰 때. 등록아이디 SYSTEM). */
    public NewGradRecruitment ensureDefault() {
        NewGradRecruitment season = findDefault();
        if (season != null) {
            return season;
        }
        season = new NewGradRecruitment();
        season.setName(props.getDefaultSeasonName());
        season.stamp(AuditedRow.SYSTEM, Times.now());
        return repository.save(season);
    }

    /** 마감하지 않은(면접 준비 · 면접 진행) 시즌들. */
    public List<NewGradRecruitment> open() {
        List<NewGradRecruitment> open = new java.util.ArrayList<NewGradRecruitment>();
        for (NewGradRecruitment season : repository.findByDeletedFalse()) {
            if (!season.isClosed()) {
                open.add(season);
            }
        }
        return open;
    }

    /**
     * 면접위원 화면이 조를 보이는 시즌들, 만든 순서(ID 순): 마감하지 않은(면접 준비 · 면접 진행) 시즌.
     * granted: 신입 면접위원 권한이 남아 있으면 마감한 시즌도 보인다(2026-12-23 사용자 결정 "마감과는 별개로 권한에 저장된 것을 기준으로").
     */
    public List<NewGradRecruitment> forInterviewer(boolean granted) {
        List<NewGradRecruitment> found = new java.util.ArrayList<NewGradRecruitment>();
        for (NewGradRecruitment season : repository.findByDeletedFalse()) {
            if (granted || !season.isClosed()) {
                found.add(season);
            }
        }
        java.util.Collections.sort(found, new java.util.Comparator<NewGradRecruitment>() {
            @Override
            public int compare(NewGradRecruitment a, NewGradRecruitment b) {
                return a.getId().compareTo(b.getId());
            }
        });
        return found;
    }

    /** 지우지 않은 시즌에 그 이름이 있는가. */
    boolean nameTaken(String name) {
        return !repository.findByNameAndDeletedFalse(name).isEmpty();
    }

    /** 그 시즌에 지원자 파일을 올렸다: 수정 칸을 맞춘다(상태는 면접 날짜로만 바뀐다. 2026-12-15). */
    public void uploaded(String id, boolean basic, String who, LocalDateTime now) {
        NewGradRecruitment season = require(id);
        season.touch(who, now);
        repository.save(season);
    }
}
