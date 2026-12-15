-- 새 구상(docs/20261204/sequences.md)의 공유 시퀀스 4개. Oracle 19c.
-- 다른 생성 스크립트(new-grad-db.sql 등)보다 먼저 돌린다.
-- 넷 모두: 1부터 1씩, 99,999,999(8자리) 다음은 다시 1(CYCLE).
-- ID: 머리글자 3자리 || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(시퀀스.NEXTVAL, 8, '0')

-- 신입용: 채용 시즌(NGR) · 사전 리포트(NGP) · 면접 종류별 리포트(NGK. 2026-12-14)
CREATE SEQUENCE new_grad_sequence START WITH 1 MINVALUE 1 MAXVALUE 99999999 INCREMENT BY 1 CYCLE CACHE 20;
-- 경력용: 첨부파일(EXA) · 불러오기 기록(EXI) · 면접(EIV) · 사전 리포트(EPR) · 면접 종류별 리포트(EKR. 2026-12-15) · 면접 방(ERM) · 받아 적은 말(EUT) · 꼬리 질문 추천(EFR) · 물었음 표시(EAM)
CREATE SEQUENCE experienced_sequence START WITH 1 MINVALUE 1 MAXVALUE 99999999 INCREMENT BY 1 CYCLE CACHE 20;
-- 질문용: 질문 묶음(NGQ) · 면접 질문(NGI) · 경력 질문 묶음(EQS) · 경력 면접 질문(EQI)
CREATE SEQUENCE question_sequence START WITH 1 MINVALUE 1 MAXVALUE 99999999 INCREMENT BY 1 CYCLE CACHE 20;
-- 공용: 페르소나(PSN) · 에이전트(AGT) · 질문 유형(QTP) · 리포트 항목(RPI) · 권한 연결(PMA)
CREATE SEQUENCE common_sequence START WITH 1 MINVALUE 1 MAXVALUE 99999999 INCREMENT BY 1 CYCLE CACHE 20;
