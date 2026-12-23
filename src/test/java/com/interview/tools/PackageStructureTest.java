package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 폴더 규칙(AGENTS.md 3장): 업무 폴더 아래를 계층 폴더로 나누고, 빈 폴더는 만들지 않는다.
 * 어기면 메시지에 옮길 폴더가 나온다. 업무를 잘못 고른 것(예: 일정 로직을 room 에 둠)은 여기서 알 수 없어 검토에서 본다.
 */
class PackageStructureTest {

    private static final File ROOT = new File("src/main/java/com/interview");
    /** 업무가 여럿이라 업무 폴더를 한 번 더 두는 패키지: experienced/schedule/service */
    private static final List<String> TRACKS = Arrays.asList("experienced", "newgrad");
    /** 업무가 하나라 바로 아래에 계층 폴더를 두는 패키지: user/service */
    private static final List<String> FEATURES = Arrays.asList("agentconfig", "auth", "persona", "systemstatus", "user");
    /** 공통 성격이라 나누지 않는 패키지. 새 업무 패키지는 여기가 아니라 위의 둘 가운데 하나에 넣는다. */
    private static final List<String> FLAT = Arrays.asList("agent", "apidocs", "briefing", "common", "internal", "mail", "scheduler", "seed");
    private static final List<String> LAYERS = Arrays.asList("controller", "service", "repository", "mapper", "entity", "dto");

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/|//[^\\n]*", Pattern.DOTALL);
    private static final Pattern ENTITY = Pattern.compile("^@(Entity|Embeddable|MappedSuperclass)\\b", Pattern.MULTILINE);
    private static final Pattern SERVICE = Pattern.compile("^@(Service|Component|Configuration|ConfigurationProperties)\\b", Pattern.MULTILINE);
    private static final Pattern REPOSITORY = Pattern.compile("\\binterface \\w+(<[^{]*>)?\\s+extends[^{]*Repository\\b");

    @Test
    void everyFileIsInItsLayerFolder() throws Exception {
        List<String> wrong = new ArrayList<String>();
        for (File top : children(ROOT)) {
            String name = top.getName();
            if (!top.isDirectory() || FLAT.contains(name)) {
                continue;
            }
            if (TRACKS.contains(name)) {
                for (File topic : children(top)) {
                    if (topic.isDirectory() && !LAYERS.contains(topic.getName())) {
                        checkFeature(topic, wrong);
                    } else {
                        wrong.add(path(topic) + "  → " + name + "/<업무>/<계층>/ 아래로");
                    }
                }
            } else if (FEATURES.contains(name)) {
                checkFeature(top, wrong);
            } else {
                wrong.add(path(top) + "  → 새 패키지다. 이 테스트의 TRACKS · FEATURES 와 AGENTS.md 3장의 표에 넣는다");
            }
        }
        assertThat(wrong).as("폴더 규칙(AGENTS.md 3장)과 다른 곳에 있다. 화살표가 가리키는 곳으로 옮긴다").isEmpty();
    }

    @Test
    void thereIsNoEmptyFolder() {
        List<String> empty = new ArrayList<String>();
        collectEmpty(ROOT, empty);
        assertThat(empty).as("자바 클래스가 없는 폴더다. 지운다(폴더는 첫 파일이 생길 때 만든다. .gitkeep · package-info.java 로 자리만 잡지 않는다)").isEmpty();
    }

    private static void checkFeature(File feature, List<String> wrong) throws Exception {
        for (File layer : children(feature)) {
            if (!layer.isDirectory() || !LAYERS.contains(layer.getName())) {
                wrong.add(path(layer) + "  → " + path(feature) + "/ 아래의 계층 폴더 " + LAYERS + " 로");
                continue;
            }
            for (File f : children(layer)) {
                if (f.isDirectory()) {
                    wrong.add(path(f) + "  → 계층 폴더 아래에는 폴더를 두지 않는다");
                    continue;
                }
                String must = layerOf(f);
                boolean strict = Arrays.asList("controller", "repository", "mapper", "entity").contains(layer.getName());
                if (must == null ? strict : !must.equals(layer.getName())) {
                    wrong.add(path(f) + "  → " + (must == null ? "service · dto 가운데 맞는 곳" : path(feature) + "/" + must) + "/ 로");
                }
            }
        }
    }

    /** 어노테이션과 이름으로 알 수 있는 계층. 모르면 null(service · dto 는 사람이 고른다). */
    private static String layerOf(File f) throws Exception {
        String name = f.getName().replace(".java", "");
        String code = COMMENT.matcher(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)).replaceAll("");
        if (code.contains("@RestController")) {
            return "controller";
        }
        if (ENTITY.matcher(code).find() || name.endsWith("Key")) {
            return "entity";
        }
        if (REPOSITORY.matcher(code).find()) {
            return "repository";
        }
        if (code.contains("@Mapper") || name.endsWith("QueryMapper")) { // 채용 시스템 뷰의 매퍼는 @Mapper 없이 따로 연결한다
            return "mapper";
        }
        if (SERVICE.matcher(code).find()) {
            return "service";
        }
        return name.endsWith("Row") ? "dto" : null;
    }

    /** 돌려주는 값: 이 폴더 아래에 자바 클래스가 있는지. */
    private static boolean collectEmpty(File dir, List<String> empty) {
        boolean has = false;
        for (File f : children(dir)) {
            has |= f.isDirectory() ? collectEmpty(f, empty) : f.getName().endsWith(".java") && !"package-info.java".equals(f.getName());
        }
        if (!has) {
            empty.add(path(dir));
        }
        return has;
    }

    private static List<File> children(File dir) {
        File[] files = dir.listFiles();
        assertThat(files).as("폴더를 읽지 못했다: " + dir).isNotNull();
        Arrays.sort(files);
        return Arrays.asList(files);
    }

    private static String path(File f) {
        return ROOT.toURI().relativize(f.toURI()).getPath().replaceAll("/$", "");
    }
}
