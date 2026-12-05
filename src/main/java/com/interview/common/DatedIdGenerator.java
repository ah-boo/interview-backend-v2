package com.interview.common;

import java.io.Serializable;
import java.time.format.DateTimeFormatter;
import java.util.Properties;

import org.hibernate.HibernateException;
import org.hibernate.MappingException;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.id.enhanced.SequenceStyleGenerator;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.type.LongType;
import org.hibernate.type.Type;

/**
 * 새 DB 구상의 글자 ID 를 만든다(`docs/db-v2/20261204/sequences.md` 2절).
 * 모양: 머리글자 3자리 + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움) = 19자. 예 PSN2026120400000001.
 *
 * 쓰는 법(엔티티의 ID 칸):
 * <pre>
 * &#64;GeneratedValue(generator = "personaId")
 * &#64;GenericGenerator(name = "personaId", strategy = DatedIdGenerator.STRATEGY, parameters = {
 *         &#64;Parameter(name = "sequence_name", value = "common_sequence"),
 *         &#64;Parameter(name = "increment_size", value = "1"),
 *         &#64;Parameter(name = "prefix", value = "PSN") })
 * </pre>
 * - 시퀀스는 공유 시퀀스 넷(new_grad_sequence · experienced_sequence · question_sequence · common_sequence) 가운데 하나다. 1씩 늘어난다(increment_size 1).
 * - 날짜는 업무 시간대의 오늘이다({@link Times#today()}).
 * - 시퀀스는 99,999,999 다음 1로 돌아가므로(운영 DB 의 CYCLE) 번호가 8자리를 넘지 않는다. 로컬 H2 의 시퀀스는 돌지 않아 여기서도 8자리로 맞춘다.
 */
public class DatedIdGenerator extends SequenceStyleGenerator {

    public static final String STRATEGY = "com.interview.common.DatedIdGenerator";
    public static final String PREFIX = "prefix";
    private static final long MAX = 99999999L;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private String prefix;

    @Override
    public void configure(Type type, Properties params, ServiceRegistry serviceRegistry) throws MappingException {
        prefix = params.getProperty(PREFIX);
        if (prefix == null || !prefix.matches("[A-Z]{3}")) {
            throw new MappingException("글자 ID 의 머리글자(prefix)는 영문 대문자 3자리여야 합니다: " + prefix);
        }
        // ID 칸은 글자지만 시퀀스에서는 수를 받는다.
        super.configure(LongType.INSTANCE, params, serviceRegistry);
    }

    @Override
    public Serializable generate(SharedSessionContractImplementor session, Object object) throws HibernateException {
        long next = ((Number) super.generate(session, object)).longValue();
        return format(prefix, Times.today().format(DAY), next);
    }

    /** 머리글자 + 날짜 8자리 + 번호 8자리. 번호가 8자리를 넘으면 1부터 다시 센 값으로 바꾼다. */
    static String format(String prefix, String day, long number) {
        long within = (number - 1) % MAX + 1;
        return prefix + day + String.format("%08d", Long.valueOf(within));
    }
}
