package com.interview.code;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ClassPathResource;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;

/**
 * 서버가 처음 넣는 코드 그룹과 코드: 새 DB 구상(`system-db.sql`)의 시드(그룹 30 · 코드 116. 2026-12-11 판단 결과 그룹을 뺐다)를 리소스 `code/code-defaults.tsv` 에서 읽는다(2026-12-06).
 * 없는 그룹만 그 코드와 함께 넣는다(이미 있는 그룹 · 사람이 고친 코드는 건드리지 않는다).
 * 다만 배지 색은 2026-12-06 에 시드에 생겼으므로, 앞 판의 시드로 들어가 아무도 고치지 않은 코드의 빈 배지 색은 채운다({@link CodeService#insertDefaultsIfMissing()}).
 */
final class CodeDefaults {

    static final String RESOURCE = "code/code-defaults.tsv";

    private CodeDefaults() {
    }

    /** 그룹 하나와 그 코드(파일의 순서대로). */
    static final class Seed {
        final CodeGroup group;
        final List<CommonCode> codes = new ArrayList<CommonCode>();

        Seed(CodeGroup group) {
            this.group = group;
        }
    }

    /** 파일의 그룹 순서대로. 코드의 순서 칸은 그룹 안의 순서(1부터)다. */
    static List<Seed> load() {
        Map<String, Seed> seeds = new LinkedHashMap<String, Seed>();
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream();
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] f = line.split("\t", -1);
                if ("G".equals(f[0])) {
                    CodeGroup g = new CodeGroup();
                    g.setGroupCode(f[1]);
                    g.setName(f[2]);
                    g.setDescription(value(f[3]));
                    g.setSortOrder(seeds.size() + 1);
                    g.stamp(AuditedRow.SYSTEM, Times.now());
                    seeds.put(f[1], new Seed(g));
                } else if ("C".equals(f[0])) {
                    Seed seed = seeds.get(f[1]);
                    CommonCode c = new CommonCode();
                    c.setGroupCode(f[1]);
                    c.setCode(f[2]);
                    c.setName(f[3]);
                    c.setDescription(value(f[4]));
                    c.setExtra1(value(f[5]));
                    c.setExtra2(value(f[6]));
                    c.setExtra3(value(f[7]));
                    c.setTone(value(f[8]));
                    c.setEnabled(Boolean.valueOf("Y".equals(f[9])));
                    c.setSortOrder(seed.codes.size() + 1);
                    c.stamp(AuditedRow.SYSTEM, Times.now());
                    seed.codes.add(c);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("코드 기본값 파일을 읽지 못했습니다: " + RESOURCE, e);
        }
        return new ArrayList<Seed>(seeds.values());
    }

    private static String value(String s) {
        return "\\N".equals(s) ? null : s;
    }
}
