package com.interview.user;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * app.hr.mode=fake: 지어낸 견본 사람 · 부서(리소스 `people/sample-people.tsv` · `people/sample-departments.tsv`). 실제 사람 · 부서가 아니다.
 * 사내 USERS · DEPARTMENT 의 칸을 그대로 흉내 낸다. 메일 주소는 예시용 도메인 example.com 이다(실제로 가지 않는다).
 * local 시드 · 신입 견본 · 가짜 채용 시스템(FakeExperiencedSource)의 면접위원과 테스트가 쓰는 사번이 들어 있다.
 */
@Component
@ConditionalOnProperty(prefix = "app.hr", name = "mode", havingValue = "fake", matchIfMissing = true)
public class FakePersonDirectory implements PersonDirectory {

    private final Map<String, Department> departments = new LinkedHashMap<String, Department>();
    private final Map<String, Person> people = new LinkedHashMap<String, Person>();

    public FakePersonDirectory() {
        for (String[] d : read("people/sample-departments.tsv", 2)) {
            departments.put(d[0], new Department(d[0], d[1]));
        }
        for (String[] p : read("people/sample-people.tsv", 5)) {
            Department d = departments.get(p[2]);
            if (d == null) {
                throw new IllegalStateException("견본 사람의 부서가 견본 부서에 없습니다: " + p[0] + " " + p[2]);
            }
            people.put(p[0], new Person(p[0], p[1], d.getCode(), d.getName(), p[3], p[4].isEmpty() ? null : p[4]));
        }
    }

    @Override
    public Optional<Person> find(String employeeNo) {
        return Optional.ofNullable(employeeNo == null ? null : people.get(employeeNo.trim()));
    }

    @Override
    public List<Department> searchDepartments(String q, int limit) {
        List<Department> out = new ArrayList<Department>();
        String k = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (k.isEmpty()) {
            return out;
        }
        for (Department d : departments.values()) {
            if (out.size() < limit && (d.getName().toLowerCase(Locale.ROOT).contains(k) || d.getCode().toLowerCase(Locale.ROOT).contains(k))) {
                out.add(d);
            }
        }
        return out;
    }

    @Override
    public Optional<Department> findDepartment(String code) {
        return Optional.ofNullable(code == null ? null : departments.get(code.trim()));
    }

    @Override
    public int memberCount(String departmentCode) {
        int n = 0;
        for (Person p : people.values()) {
            if (p.getDepartmentCode().equals(departmentCode)) {
                n++;
            }
        }
        return n;
    }

    /** 탭으로 나눈 줄을 읽는다. 첫 줄(머리글) · 빈 줄 · # 으로 시작하는 줄은 건너뛴다. */
    private static List<String[]> read(String resource, int columns) {
        List<String[]> rows = new ArrayList<String[]>();
        InputStream in = FakePersonDirectory.class.getClassLoader().getResourceAsStream(resource);
        if (in == null) {
            throw new IllegalStateException("견본 파일이 없습니다: " + resource);
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            boolean header = true;
            while ((line = r.readLine()) != null) {
                if (header) {
                    header = false;
                    continue;
                }
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] cells = line.split("\t", -1);
                if (cells.length != columns) {
                    throw new IllegalStateException("견본 파일의 칸 수가 맞지 않습니다: " + resource + " : " + line);
                }
                for (int i = 0; i < cells.length; i++) {
                    cells[i] = cells[i].trim();
                }
                rows.add(cells);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return rows;
    }
}
