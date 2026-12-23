package com.interview.user.service;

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

import com.interview.user.entity.HrUser;

/**
 * app.hr.mode=fake: 지어낸 견본 사람 · 부서(리소스 `people/sample-people.tsv` · `people/sample-departments.tsv`)를 DB 없이 메모리에서 읽는다. 실제 사람 · 부서가 아니다.
 * 같은 파일을 로컬 · 테스트의 USERS · DEPARTMENT 표에도 넣는다(app.hr.mode=db 의 견본. HrSampleSeed). 2026-12-18 부터 기본은 db 이고,
 * 이 구현은 DB 없이 도는 단위 테스트가 쓴다. 재직(STATUS 0) · 휴직(3)만 사람으로 본다.
 * 메일 주소는 예시용 도메인 example.com 이다(실제로 가지 않는다). 신입 견본 · 가짜 채용 시스템(FakeExperiencedSource)의 면접위원과 테스트가 쓰는 사번이 들어 있다.
 */
@Component
@ConditionalOnProperty(prefix = "app.hr", name = "mode", havingValue = "fake")
public class FakePersonDirectory implements PersonDirectory {

    private final Map<String, Department> departments = new LinkedHashMap<String, Department>();
    private final Map<String, Person> people = new LinkedHashMap<String, Person>();

    public FakePersonDirectory() {
        for (Map<String, String> d : read("people/sample-departments.tsv")) {
            departments.put(d.get("DEPT_CODE"), new Department(d.get("DEPT_CODE"), d.get("DEPT_NAME")));
        }
        for (Map<String, String> p : read("people/sample-people.tsv")) {
            Department d = departments.get(p.get("DEPT_CODE"));
            if (d == null) {
                throw new IllegalStateException("견본 사람의 부서가 견본 부서에 없습니다: " + p.get("EMP_NO") + " " + p.get("DEPT_CODE"));
            }
            // 재직(0) · 휴직(3)만 사람으로 보고(2026-12-19), 사람 ID 는 녹스아이디다(DbPersonDirectory 와 같다. 2026-12-18)
            if (HrUser.ACTIVE.contains(p.get("STATUS"))) {
                String mail = p.get("EMAIL");
                String id = p.get("KNOX_ID");
                people.put(id, new Person(id, id, d.getCode(), d.getName(), p.get("NAME"), mail.isEmpty() ? null : mail));
            }
        }
    }

    @Override
    public Optional<Person> find(String employeeNo) {
        if (employeeNo == null) {
            return Optional.empty();
        }
        Person exact = people.get(employeeNo.trim());
        if (exact != null) {
            return Optional.of(exact);
        }
        // 대소문자를 가리지 않는다(DbPersonDirectory 와 같다)
        for (Person p : people.values()) {
            if (p.getEmployeeNo().equalsIgnoreCase(employeeNo.trim())) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    /** 저장된 ID 는 정확히 같은 값으로만 찾는다(DbPersonDirectory 와 같다). */
    @Override
    public Optional<Person> findStored(String employeeNo) {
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

    /**
     * 탭으로 나눈 줄을 첫 줄(머리글 = 사내 표의 칸 이름)을 열쇠로 읽는다. 빈 줄 · # 으로 시작하는 줄은 건너뛴다. 값은 앞뒤 공백을 뗀다(빈 칸은 빈 글).
     * 로컬 견본 넣기(HrSampleSeed)도 이것으로 읽는다.
     */
    public static List<Map<String, String>> read(String resource) {
        List<Map<String, String>> rows = new ArrayList<Map<String, String>>();
        InputStream in = FakePersonDirectory.class.getClassLoader().getResourceAsStream(resource);
        if (in == null) {
            throw new IllegalStateException("견본 파일이 없습니다: " + resource);
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            String[] header = null;
            while ((line = r.readLine()) != null) {
                if (header == null) {
                    header = line.split("\t", -1);
                    continue;
                }
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] cells = line.split("\t", -1);
                if (cells.length != header.length) {
                    throw new IllegalStateException("견본 파일의 칸 수가 맞지 않습니다: " + resource + " : " + line);
                }
                Map<String, String> row = new LinkedHashMap<String, String>();
                for (int i = 0; i < cells.length; i++) {
                    row.put(header[i].trim(), cells[i].trim());
                }
                rows.add(row);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return rows;
    }
}
