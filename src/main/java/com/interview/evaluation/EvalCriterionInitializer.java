package com.interview.evaluation;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ResourceLoader;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.interview.interview.InterviewType;
import com.interview.recruitment.Track;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

/**
 * 서버가 뜰 때 평가 항목 표(IV_EVAL_CRITERION)가 비어 있으면 처음 값을 넣는다(모든 프로파일. 2026-11-29 검토 27번).
 * 전에는 평가 항목을 넣는 코드가 local 의 가짜 데이터 넣기뿐이라 dev · prod 에서는 평가 항목이 0건이었다.
 *
 * <ul>
 * <li>처음 값은 파일(app.evaluation.criteria-location. 기본 classpath:eval-criteria.yml)에서 읽는다.
 * 사내에서는 그 파일을 현업의 실제 평가 항목으로 바꾼다.</li>
 * <li>표에 한 줄이라도 있으면 아무것도 하지 않는다(넣은 뒤에 고친 항목을 덮지 않는다).</li>
 * <li>한 번에 통째로 넣는다(중간에 실패하면 아무것도 들어가지 않는다). 서버 여러 대가 동시에 뜨면 유니크 제약에 걸린 쪽이 넘어간다.</li>
 * </ul>
 */
@Component
@Order(5)
@RequiredArgsConstructor
public class EvalCriterionInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EvalCriterionInitializer.class);

    private final EvalCriterionRepository criterionRepository;
    private final EvaluationProperties props;
    private final ResourceLoader resourceLoader;
    private final TransactionTemplate transactionTemplate;

    @Getter
    @Setter
    public static class File {
        private List<Group> criteria = new ArrayList<Group>();
    }

    @Getter
    @Setter
    public static class Group {
        private Track track;
        private InterviewType interviewType;
        private List<Item> items = new ArrayList<Item>();
    }

    @Getter
    @Setter
    public static class Item {
        private String code;
        private String name;
        private String description;
        private int maxScore = 5;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int inserted = insertDefaultsIfEmpty();
            if (inserted > 0) {
                log.info("평가 항목의 처음 값 {}건을 넣었습니다({}).", Integer.valueOf(inserted), props.getCriteriaLocation());
            }
        } catch (DataIntegrityViolationException e) {
            log.info("평가 항목의 처음 값은 다른 서버가 이미 넣었습니다.");
        }
    }

    /** 표가 비어 있으면 파일의 항목을 넣는다. 돌려주는 값은 넣은 건수(이미 있었으면 0). */
    public int insertDefaultsIfEmpty() {
        if (criterionRepository.count() > 0) {
            return 0;
        }
        final List<EvalCriterion> rows = read();
        Integer n = transactionTemplate.execute(status -> {
            if (criterionRepository.count() > 0) {
                return Integer.valueOf(0);
            }
            criterionRepository.saveAll(rows);
            return Integer.valueOf(rows.size());
        });
        return n == null ? 0 : n.intValue();
    }

    /** 파일을 읽어 넣을 줄로 바꾼다. 파일이 틀리면 서버가 뜨지 않는다(무엇이 틀렸는지 적는다). */
    List<EvalCriterion> read() {
        String location = props.getCriteriaLocation();
        ObjectMapper yaml = new ObjectMapper(new YAMLFactory()).configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
        File file;
        try (InputStream in = resourceLoader.getResource(location).getInputStream()) {
            file = yaml.readValue(in, File.class);
        } catch (IOException e) {
            throw new IllegalStateException("평가 항목의 처음 값을 읽을 수 없습니다: " + location, e);
        }
        List<EvalCriterion> rows = new ArrayList<EvalCriterion>();
        Set<String> seen = new HashSet<String>();
        for (Group g : file.getCriteria()) {
            if (g.getTrack() == null || g.getInterviewType() == null) {
                throw new IllegalStateException("평가 항목의 처음 값: track 과 interviewType 을 적어 주세요(" + location + ").");
            }
            int order = 0;
            for (Item item : g.getItems()) {
                String code = item.getCode() == null ? "" : item.getCode().trim();
                String name = item.getName() == null ? "" : item.getName().trim();
                String where = g.getTrack() + " · " + g.getInterviewType() + " · " + code;
                if (code.isEmpty() || name.isEmpty()) {
                    throw new IllegalStateException("평가 항목의 처음 값: code 와 name 을 적어 주세요(" + where + ").");
                }
                if (code.length() > 50 || name.length() > 100 || (item.getDescription() != null && item.getDescription().length() > 1000)) {
                    throw new IllegalStateException("평가 항목의 처음 값: code 50자, name 100자, description 1000자까지입니다(" + where + ").");
                }
                if (item.getMaxScore() < 1) {
                    throw new IllegalStateException("평가 항목의 처음 값: maxScore 는 1 이상입니다(" + where + ").");
                }
                if (!seen.add(g.getTrack() + "/" + g.getInterviewType() + "/" + code)) {
                    throw new IllegalStateException("평가 항목의 처음 값: 같은 code 가 두 번 있습니다(" + where + ").");
                }
                EvalCriterion c = new EvalCriterion();
                c.setTrack(g.getTrack());
                c.setInterviewType(g.getInterviewType());
                c.setCode(code);
                c.setName(name);
                c.setDescription(item.getDescription());
                c.setMaxScore(item.getMaxScore());
                c.setOrderNo(++order);
                rows.add(c);
            }
        }
        return rows;
    }
}
