package com.interview;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 문서에 적힌 파일 이름이 실제로 있는지 확인한다(스프링을 띄우지 않는 순수 테스트).
 *
 * <p>왜 있나: AI 코딩 도구(OpenCode)는 AGENTS.md 와 .opencode/skills 의 글을 그대로 따른다.
 * 문서에 없는 파일 이름이 남아 있으면 그 파일을 찾아 헤매거나 예전 방식으로 만든다.
 *
 * <ul>
 * <li>보는 문서: AGENTS.md, README.md, .opencode/skills/&#42;/SKILL.md, docs/&#42;.md(docs/licenses.md 와 docs/contract/ 는 보지 않는다)</li>
 * <li>보는 것: 백틱 안의 글 가운데 .java .yml .yaml .sql .gradle .properties .xml 로 끝나는 파일 경로</li>
 * <li>건너뛰는 것: &lt; &gt; * { 나 빈칸, 한글이 든 것(경로가 아니라 예시다), ~ 로 시작하는 것(내 PC 의 파일), 다른 레포의 경로, ALLOW 에 적은 것</li>
 * <li>찾는 곳: 저장소 맨 위, src/main/java/com/interview, src/test/java/com/interview, src/main/resources, src/test/resources, docs, 그 문서가 있는 폴더.
 * / 가 없는 이름(예: BriefingService.java)은 저장소 어디에든 그 이름의 파일이 있으면 통과한다</li>
 * </ul>
 * 실패하면 문서를 고쳐서 통과시킨다(이 파일의 규칙을 늦추지 않는다).
 */
class DocsReferenceTest {

    /** 일부러 없는 파일을 가리키는 것(예시). 될 수 있는 대로 짧게 두고, 줄마다 까닭을 적는다. */
    private static final Set<String> ALLOW = new HashSet<String>(Arrays.asList(
            // DB 를 바꾼 내용을 적는 파일 이름의 예시다(docs/database.md, skill add-entity-and-migration). db/oracle/changes 폴더는 아직 없다
            "20261120_add_interview_location.sql"));

    /** 다른 레포(프론트 · Agent · 공통 문서)의 경로는 여기서 확인할 수 없다. */
    private static final String[] OTHER_REPOS = { "interview-frontend", "interview-agent", "docs-v2", "app/", "src/api/", "src/features/",
            "src/mocks/", "config/providers" };

    private static final Pattern TOKEN = Pattern.compile("`([^`\\n]+)`");
    private static final Pattern EXT = Pattern.compile(".*\\.(java|yml|yaml|sql|gradle|properties|xml)$");
    private static final Pattern NON_ASCII = Pattern.compile("[^\\x00-\\x7f]");
    private static final String[] BASES = { "", "src/main/java/com/interview", "src/test/java/com/interview", "src/main/java", "src/main/resources",
            "src/test/resources", "docs" };

    @Test
    void filesNamedInDocumentsExist() throws IOException {
        File root = new File("").getAbsoluteFile();
        Set<String> names = new HashSet<String>();
        collectNames(root, names);
        List<String> missing = new ArrayList<String>();
        for (File doc : documents(root)) {
            List<String> lines = Files.readAllLines(doc.toPath(), StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                Matcher m = TOKEN.matcher(lines.get(i));
                while (m.find()) {
                    String token = m.group(1).trim();
                    if (token.startsWith("classpath:")) { // 설정값 그대로 적은 것. 실제 파일은 src/main/resources 에 있다
                        token = token.substring("classpath:".length());
                    }
                    if (!isPath(token) || exists(root, doc, token, names)) {
                        continue;
                    }
                    missing.add(root.toPath().relativize(doc.toPath()).toString().replace('\\', '/') + ":" + (i + 1) + "  " + token);
                }
            }
        }
        assertThat(missing).as("문서에 적힌 파일이 없습니다. 문서의 파일 이름을 지금 코드에 맞게 고쳐 주세요").isEmpty();
    }

    private static boolean isPath(String token) {
        if (!EXT.matcher(token).matches() || NON_ASCII.matcher(token).find()) {
            return false;
        }
        if (token.contains("<") || token.contains(">") || token.contains("*") || token.contains("{") || token.contains(" ")
                || token.startsWith("http") || token.startsWith("~")) { // ~ 로 시작하면 내 PC 의 파일이다(저장소 밖)
            return false;
        }
        for (String other : OTHER_REPOS) {
            if (token.startsWith(other)) {
                return false;
            }
        }
        return !ALLOW.contains(token) && !ALLOW.contains(token.substring(token.lastIndexOf('/') + 1));
    }

    private static boolean exists(File root, File doc, String token, Set<String> names) {
        for (String base : BASES) {
            if (new File(base.isEmpty() ? root : new File(root, base), token).isFile()) {
                return true;
            }
        }
        if (new File(doc.getParentFile(), token).isFile()) {
            return true;
        }
        return token.indexOf('/') < 0 && names.contains(token);
    }

    private static List<File> documents(File root) {
        List<File> docs = new ArrayList<File>();
        addIfFile(docs, new File(root, "AGENTS.md"));
        addIfFile(docs, new File(root, "README.md"));
        File[] skills = new File(root, ".opencode/skills").listFiles();
        if (skills != null) {
            for (File skill : skills) {
                addIfFile(docs, new File(skill, "SKILL.md"));
            }
        }
        File[] mds = new File(root, "docs").listFiles();
        if (mds != null) {
            for (File md : mds) {
                if (md.getName().endsWith(".md") && !"licenses.md".equals(md.getName())) {
                    addIfFile(docs, md);
                }
            }
        }
        return docs;
    }

    private static void addIfFile(List<File> docs, File f) {
        if (f.isFile()) {
            docs.add(f);
        }
    }

    private static void collectNames(File dir, Set<String> names) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File c : children) {
            String n = c.getName();
            if (c.isDirectory()) {
                if (!".git".equals(n) && !"build".equals(n) && !".gradle".equals(n) && !"data".equals(n) && !"node_modules".equals(n)) {
                    collectNames(c, names);
                }
            } else {
                names.add(n);
            }
        }
    }
}
