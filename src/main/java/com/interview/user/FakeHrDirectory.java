package com.interview.user;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** app.hr.mode=fake: 지어낸 견본 네 명만 아는 인사 정보(화면의 가짜 서버와 같은 값). 실제 사람이 아니다. */
@Component
@ConditionalOnProperty(prefix = "app.hr", name = "mode", havingValue = "fake", matchIfMissing = true)
public class FakeHrDirectory implements HrDirectory {

    private final Map<String, Person> people = new LinkedHashMap<String, Person>();

    public FakeHrDirectory() {
        add("E1010", "한지우", "People팀");
        add("E1011", "오민석", "SW개발2그룹");
        add("E1012", "서예린", "AI연구소");
        add("E1013", "문태호", "HW설계팀");
    }

    @Override
    public Optional<Person> find(String employeeNo) {
        return Optional.ofNullable(people.get(employeeNo));
    }

    private void add(String employeeNo, String name, String department) {
        people.put(employeeNo, new Person(employeeNo, name, department));
    }
}
