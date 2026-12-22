-- 주기 작업의 잠금 표 SHEDLOCK(2026-12-22. ShedLock 라이브러리가 정한 표다. 표 · 칸 이름은 라이브러리가 정한 그대로이고 길이는 사용자가 알려 준 사내 정의다).
--
-- 운영 DB 에는 돌리지 않는다: 운영에는 SHEDLOCK 이 이미 있다.
-- 개발 DB: ./gradlew generatePrefixedSchema 가 만든 build/db/oracle-prefixed/inhouse/shedlock.sql(DEV_SHEDLOCK)을 돌린다.
--          개발과 운영이 같은 DB 계정을 쓰므로 표를 같이 쓰면 안 된다(개발 서버가 잠근 동안 운영 서버가 그 작업을 건너뛴다).
-- 로컬 · 테스트(H2)는 이 파일을 쓰지 않는다: Hibernate 가 엔티티(common.SchedulerLockRow)로 표를 만든다.
-- 이 파일은 schema.sql · design-constraints.sql · reset-app-tables.sql 과 따로다(그 셋은 우리가 만드는 표만 다룬다).
-- 줄은 서버가 넣는다(작업 하나가 한 줄). 손으로 지우지 않는다: 서버는 줄이 있다고 기억하고 있어, 지우면 다시 띄울 때까지 그 작업이 돌지 않는다.
-- 엔티티와 칸 이름 · 길이가 같은지는 InhouseTableTest 가 본다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 시각 칸의 자릿수(TIMESTAMP(3))는 라이브러리 문서의 값이다.

CREATE TABLE SHEDLOCK (
    NAME                VARCHAR2(100 BYTE) NOT NULL,
    LOCK_UNTIL          TIMESTAMP(3) NOT NULL,
    LOCKED_AT           TIMESTAMP(3) NOT NULL,
    LOCKED_BY           VARCHAR2(255 BYTE) NOT NULL,
    CONSTRAINT PK_SHEDLOCK PRIMARY KEY (NAME)
);

COMMENT ON TABLE SHEDLOCK IS '주기 작업의 잠금. 작업 하나가 한 줄. ShedLock 라이브러리가 읽고 쓴다';
COMMENT ON COLUMN SHEDLOCK.NAME IS '잠금 이름. 작업마다 하나';
COMMENT ON COLUMN SHEDLOCK.LOCK_UNTIL IS '이 시각까지 잠겨 있다(UTC). 지났으면 누구나 차지할 수 있다';
COMMENT ON COLUMN SHEDLOCK.LOCKED_AT IS '마지막으로 잠근 시각(UTC)';
COMMENT ON COLUMN SHEDLOCK.LOCKED_BY IS '마지막으로 잠근 서버 이름';
