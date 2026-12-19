package com.interview.tools;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.persistence.Entity;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import com.interview.common.InhouseTable;
import com.interview.common.TablePrefixNamingStrategy;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.tool.hbm2ddl.SchemaExport;
import org.hibernate.tool.schema.TargetType;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.orm.jpa.hibernate.SpringImplicitNamingStrategy;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

/**
 * JPA 엔티티로부터 Oracle DDL 을 만든다. DB 연결이 필요 없다.
 *
 * 실행: ./gradlew generateOracleSchema   → db/oracle/schema.sql 을 다시 쓴다.
 * 엔티티를 바꾸면 반드시 다시 실행한다. 안 하면 OracleSchemaTest 가 실패한다.
 *
 * 표의 칸과 복합 기본 키의 칸은 설계 SQL 의 순서로 적는다(2026-12-16). Hibernate 는 알파벳순으로 적어, 그대로 두면 앞 칸으로 찾는 조회가 인덱스를 타지 못한다.
 * 이름 규칙은 운영과 같다(common.TablePrefixNamingStrategy 에 접두사 없이 + SpringImplicitNamingStrategy). 이름은 엔티티에 적은 대문자 그대로 나온다.
 */
public final class OracleSchemaGenerator {

    public static final String DIALECT = "org.hibernate.dialect.Oracle12cDialect";

    private static final Pattern TABLE = Pattern.compile("create table (\\w+) \\(\\n(.*?)\\n    \\);", Pattern.DOTALL);
    private static final Pattern PRIMARY_KEY = Pattern.compile("(create table (\\w+) \\([^;]*?primary key \\()([^)]*)\\)");

    private static final String HEADER = "-- 면접 지원 백엔드 Oracle 스키마.\n"
            + "-- 이 파일은 자동 생성된다. 직접 고치지 말고 엔티티를 고친 뒤 ./gradlew generateOracleSchema 를 실행한다.\n"
            + "-- 운영 DB 에 이미 테이블이 있으면 이 파일을 통째로 실행하지 말고, 바뀐 부분만 ALTER 문으로 옮긴다(docs/database.md).\n\n";

    private OracleSchemaGenerator() {
    }

    public static void main(String[] args) throws IOException {
        File out = new File(args.length > 0 ? args[0] : "db/oracle/schema.sql");
        if (out.getParentFile() != null) {
            out.getParentFile().mkdirs();
        }
        Files.write(out.toPath(), generate().getBytes(StandardCharsets.UTF_8));
        System.out.println("Oracle DDL 생성: " + out.getAbsolutePath());
    }

    /**
     * 우리가 만드는 표의 엔티티 클래스 이름(정렬됨). 사내에 이미 있는 표를 흉내 낸 엔티티(@InhouseTable. USERS · DEPARTMENT)는 빼고,
     * 그 표는 db/oracle/inhouse/ 의 스크립트와 InhouseTableTest 가 맡는다(2026-12-18).
     */
    public static Set<String> entityClassNames() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        scanner.addExcludeFilter(new AnnotationTypeFilter(InhouseTable.class));
        Set<String> names = new TreeSet<String>();
        for (BeanDefinition bd : scanner.findCandidateComponents("com.interview")) {
            names.add(bd.getBeanClassName());
        }
        return names;
    }

    public static StandardServiceRegistry registry() {
        return new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", DIALECT)
                .applySetting("hibernate.temp.use_jdbc_metadata_defaults", "false")
                .build();
    }

    public static Metadata metadata(StandardServiceRegistry registry) {
        MetadataSources sources = new MetadataSources(registry);
        for (String name : entityClassNames()) {
            try {
                sources.addAnnotatedClass(Class.forName(name));
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
        return sources.getMetadataBuilder()
                .applyPhysicalNamingStrategy(new TablePrefixNamingStrategy(""))
                .applyImplicitNamingStrategy(new SpringImplicitNamingStrategy())
                .build();
    }

    /** create table 마다 복합 기본 키의 칸 순서를 설계와 같게 바꾼다. 칸이 설계와 다르면 멈춘다. */
    static String designKeyOrder(String ddl) throws IOException {
        Map<String, List<String>> design = DesignConstraintsGenerator.primaryKeys(new File("."));
        Matcher m = PRIMARY_KEY.matcher(ddl);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            List<String> columns = new ArrayList<String>();
            for (String column : m.group(3).split(",")) {
                columns.add(column.trim());
            }
            List<String> wanted = design.get(m.group(2));
            if (wanted == null || !new HashSet<String>(wanted).equals(new HashSet<String>(columns))) {
                throw new IllegalStateException("기본 키가 설계 SQL 과 다릅니다: " + m.group(2) + " 엔티티 " + columns + ", 설계 " + wanted);
            }
            m.appendReplacement(out, Matcher.quoteReplacement(m.group(1) + String.join(", ", wanted) + ")"));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** create table 마다 칸을 설계의 순서로 적는다(Hibernate 는 공통 칸을 앞에, 나머지를 필드 이름순으로 적어 읽기 어렵다). 칸이 설계와 다르면 멈춘다. */
    static String designColumnOrder(String ddl) throws IOException {
        Map<String, List<String>> design = DesignConstraintsGenerator.columns(new File("."));
        Matcher m = TABLE.matcher(ddl);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            Map<String, String> lines = new HashMap<String, String>();
            String primaryKey = null;
            for (String raw : m.group(2).split("\n")) {
                String line = raw.trim();
                if (line.startsWith("primary key")) {
                    primaryKey = line;
                } else {
                    lines.put(line.split(" ")[0], line.endsWith(",") ? line : line + ",");
                }
            }
            List<String> wanted = design.get(m.group(1));
            if (wanted == null || primaryKey == null || !new HashSet<String>(wanted).equals(lines.keySet())) {
                throw new IllegalStateException("칸이 설계 SQL 과 다릅니다: " + m.group(1) + " 엔티티 " + lines.keySet() + ", 설계 " + wanted);
            }
            StringBuilder table = new StringBuilder("create table " + m.group(1) + " (\n");
            for (String column : wanted) {
                table.append("        ").append(lines.get(column)).append('\n');
            }
            table.append("        ").append(primaryKey).append("\n    );");
            m.appendReplacement(out, Matcher.quoteReplacement(table.toString()));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** 기본 키에 이름을 붙인다: PK_표(명명 규칙 2.5절. Hibernate 는 이름 없이 적어 Oracle 이 SYS_C… 로 짓는다). */
    static String primaryKeyNames(String ddl) {
        Matcher m = TABLE.matcher(ddl);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(out, Matcher.quoteReplacement(m.group().replace("\n        primary key (", "\n        constraint PK_" + m.group(1) + " primary key (")));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** DDL 전체(머리말 포함). 줄바꿈은 \n. */
    public static String generate() throws IOException {
        StandardServiceRegistry registry = registry();
        try {
            Metadata metadata = metadata(registry);
            File temp = File.createTempFile("iv-oracle-schema", ".sql");
            try {
                Files.delete(temp.toPath());
                SchemaExport export = new SchemaExport();
                export.setFormat(true);
                export.setDelimiter(";");
                export.setOutputFile(temp.getAbsolutePath());
                export.createOnly(EnumSet.of(TargetType.SCRIPT), metadata);
                String ddl = new String(Files.readAllBytes(temp.toPath()), StandardCharsets.UTF_8);
                return HEADER + primaryKeyNames(designColumnOrder(designKeyOrder(ddl.replace("\r\n", "\n").trim()))) + "\n";
            } finally {
                Files.deleteIfExists(temp.toPath());
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
