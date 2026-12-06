-- 권한 연결 표의 쓸데없는 인덱스를 지운다(2026-12-07).
--
-- 언제 쓰나: 2026-12-07 전의 schema.sql 로 만든 스키마에 한 번. 그 뒤의 schema.sql 로 만든 스키마에는 필요 없다(인덱스가 없다).
-- 무엇을:   permission_assignment_permission_code_index (permission_code). 설계(docs/db-v2/20261204/system-db.md 3.2)에 없는 인덱스다.
--            같은 표의 유니크 제약 permission_assignment_target_unique 가 permission_code 로 시작해, 권한 코드로 찾는 조회는 그 인덱스를 쓴다.
-- 확인하지 못했다: 이 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

DROP INDEX permission_assignment_permission_code_index;
