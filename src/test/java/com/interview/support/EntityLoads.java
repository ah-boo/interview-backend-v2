package com.interview.support;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;

import javax.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;

/**
 * 한 번의 호출에서 JPA 가 표마다 몇 줄을 읽었는지 센다(Hibernate 통계. 2026-12-07).
 * "지원자 한 명을 볼 때 그 지원자의 줄만 읽는다" 같은 것을 결과가 아니라 읽은 양으로 본다.
 * 통계는 세는 동안만 켠다. 뒤에서 도는 일(질문 만들기 등)도 함께 세어지니, 그런 일이 끝난 뒤에 쓴다.
 */
public final class EntityLoads {

    private final Map<String, Long> counts = new HashMap<String, Long>();

    private EntityLoads() {
    }

    public static EntityLoads during(EntityManagerFactory factory, Callable<?> call) throws Exception {
        Statistics stats = factory.unwrap(SessionFactory.class).getStatistics();
        boolean was = stats.isStatisticsEnabled();
        stats.clear();
        stats.setStatisticsEnabled(true);
        EntityLoads out = new EntityLoads();
        try {
            call.call();
            for (String name : stats.getEntityNames()) {
                out.counts.put(name, Long.valueOf(stats.getEntityStatistics(name).getLoadCount()));
            }
        } finally {
            stats.setStatisticsEnabled(was);
            stats.clear();
        }
        return out;
    }

    /** 그 엔티티(표)에서 읽은 줄 수. */
    public long of(Class<?> entity) {
        Long n = counts.get(entity.getName());
        return n == null ? 0L : n.longValue();
    }

    @Override
    public String toString() {
        return counts.toString();
    }
}
