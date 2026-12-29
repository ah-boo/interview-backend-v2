-- 면접 지원 백엔드 Oracle 스키마.
-- 이 파일은 자동 생성된다. 직접 고치지 말고 엔티티를 고친 뒤 ./gradlew generateOracleSchema 를 실행한다.
-- 운영 DB 에 이미 테이블이 있으면 이 파일을 통째로 실행하지 말고, 바뀐 부분만 ALTER 문으로 옮긴다(docs/database.md).

create sequence ITV_CMN_SEQ start with 1 increment by  1;
create sequence ITV_EXP_SEQ start with 1 increment by  1;
create sequence ITV_NEW_SEQ start with 1 increment by  1;
create sequence ITV_QST_SEQ start with 1 increment by  1;

    create table ITV_AGENT_MST (
        AGENT_ID varchar2(20 char) not null,
        TRACK varchar2(20 char) not null,
        APLCNT_TYPE varchar2(30 char) not null,
        INTV_TYPE_CD varchar2(30 char) not null,
        INTV_TYPE_NM varchar2(100 char) not null,
        USE_YN varchar2(1 char) not null,
        AI_USE_YN varchar2(1 char) not null,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_AGENT_MST primary key (AGENT_ID)
    );

    create table ITV_EXP_APLCNT_ACT (
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        ACT_TYPE varchar2(30 char),
        ACT_NM varchar2(200 char),
        STRT_DT timestamp,
        END_DT timestamp,
        ACT_DTL clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_ACT primary key (APLCNT_NO, SEQ)
    );

    create table ITV_EXP_APLCNT_ATCH (
        ATCH_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        DOC_TYPE varchar2(30 char),
        FILE_TYPE varchar2(20 char) not null,
        EXTR_STAT varchar2(20 char) not null,
        EXTR_MTHD varchar2(10 char),
        SRC_FILE_KEY varchar2(200 char) not null,
        FILE_NM varchar2(255 char) not null,
        FILE_SIZE number(19,0),
        STRG_PATH varchar2(500 char),
        EXTR_TXT clob,
        FAIL_RSN varchar2(1000 char),
        EXTR_RND number(5) not null,
        EXTR_TXT_RND number(5),
        LAST_ATMPT_DT timestamp,
        EXTR_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_ATCH primary key (ATCH_ID)
    );

    create table ITV_EXP_APLCNT_EDU (
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        EDU_LVL varchar2(30 char),
        FINAL_EDU_YN varchar2(1 char),
        INTG_PHD_YN varchar2(1 char),
        SCHL_NM varchar2(100 char),
        SCHL_LOC varchar2(100 char),
        MAJOR_FIELD varchar2(50 char),
        MAJOR_NM varchar2(100 char),
        ADMS_DT timestamp,
        GRDT_DT timestamp,
        GRDT_STAT varchar2(20 char),
        ADVSR varchar2(50 char),
        ADVSR_ENC varchar2(300 char),
        ADVSR_HASH varchar2(300 char),
        LAB_NM varchar2(100 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_EDU primary key (APLCNT_NO, SEQ)
    );

    create table ITV_EXP_APLCNT_IMP (
        IMP_ID varchar2(20 char) not null,
        IMP_TYPE varchar2(20 char) not null,
        IMP_STAT varchar2(20 char) not null,
        FAIL_RSN varchar2(1000 char),
        RCV_APLCNT_CNT number(10,0),
        NEW_APLCNT_CNT number(10,0),
        UPD_APLCNT_CNT number(10,0),
        EXIST_APLCNT_CNT number(10,0),
        NOTYPE_APLCNT_CNT number(10,0),
        NEW_ATCH_CNT number(10,0),
        RCV_SCHD_CNT number(10,0),
        SCHD_ALERT_CNT number(10,0),
        FIN_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_IMP primary key (IMP_ID)
    );

    create table ITV_EXP_APLCNT_IMP_RSLT (
        IMP_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        RSLT_CD varchar2(20 char) not null,
        APLCNT_TYPE varchar2(30 char),
        APLCNT_NM varchar2(50 char),
        APLCNT_NM_ENC varchar2(300 char),
        APLCNT_NM_HASH varchar2(300 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_IMP_RSLT primary key (IMP_ID, APLCNT_NO)
    );

    create table ITV_EXP_APLCNT_LANG_CERT (
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        CTGR varchar2(20 char),
        CERT_NM varchar2(100 char),
        LANG varchar2(30 char),
        GRD_SCORE varchar2(30 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_LANG_CERT primary key (APLCNT_NO, SEQ)
    );

    create table ITV_EXP_APLCNT_MOTV (
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        ITM_NM varchar2(200 char),
        CONT clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_MOTV primary key (APLCNT_NO, SEQ)
    );

    create table ITV_EXP_APLCNT_MST (
        APLCNT_NO varchar2(20 char) not null,
        APLCNT_TYPE varchar2(30 char),
        NM varchar2(50 char) not null,
        NM_ENC varchar2(300 char),
        NM_HASH varchar2(300 char),
        SRCNG_CHNL varchar2(50 char),
        APLY_DEPT_CD varchar2(30 char),
        APLY_DEPT_NM varchar2(100 char),
        DEPT_CD varchar2(120 char),
        LRG_JOB_CD varchar2(30 char),
        MID_JOB_CD varchar2(30 char),
        SML_JOB_CD varchar2(30 char),
        RECRTR_ID varchar2(75 char),
        DATA_BASE_DT timestamp,
        SRC_UPD_DT timestamp,
        MIL_SVC_STAT varchar2(20 char),
        MIL_PERIOD varchar2(50 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_MST primary key (APLCNT_NO)
    );

    create table ITV_EXP_APLCNT_RSCH_CARR (
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        RSCH_ORG varchar2(100 char),
        STRT_DT timestamp,
        END_DT timestamp,
        RSCH_TITLE varchar2(300 char),
        RSCH_DTL clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_RSCH_CARR primary key (APLCNT_NO, SEQ)
    );

    create table ITV_EXP_APLCNT_WORK_CARR (
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        CMPNY_NM varchar2(100 char),
        EMPL_YN varchar2(1 char),
        ENTR_DT timestamp,
        RETR_DT timestamp,
        MAIN_CARR_YN varchar2(1 char),
        JOB_TITLE varchar2(50 char),
        JOB_DUTY varchar2(100 char),
        WORK_CNTRY varchar2(50 char),
        RESP clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_APLCNT_WORK_CARR primary key (APLCNT_NO, SEQ)
    );

    create table ITV_EXP_FLW_ADPT (
        RCMD_ID varchar2(20 char) not null,
        USR_ID varchar2(75 char) not null,
        ADPT_MTHD varchar2(20 char) not null,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_FLW_ADPT primary key (RCMD_ID, USR_ID)
    );

    create table ITV_EXP_FLW_RCMD (
        RCMD_ID varchar2(20 char) not null,
        INTV_SESS_ID varchar2(20 char) not null,
        UTTR_ID varchar2(20 char),
        QST_ID varchar2(20 char),
        PREP_QST_ID varchar2(20 char),
        ORGN_TYPE varchar2(20 char) not null,
        AGENT_RCMD_KEY varchar2(50 char),
        RCMD_TXT varchar2(1000 char) not null,
        RATNL varchar2(500 char),
        AI_MODEL_NM varchar2(100 char),
        PROMPT_VER varchar2(30 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_FLW_RCMD primary key (RCMD_ID)
    );

    create table ITV_EXP_INTV_RPT (
        INTV_ID varchar2(20 char) not null,
        RPT_STAT varchar2(20 char) not null,
        CONT clob,
        AI_MODEL_NM varchar2(100 char),
        PROMPT_VER varchar2(30 char),
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp,
        NEXT_ATMPT_DT timestamp,
        FAIL_RSN varchar2(1000 char),
        SKIP_RSN varchar2(30 char),
        GEN_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_INTV_RPT primary key (INTV_ID)
    );

    create table ITV_EXP_INTV_SCHD (
        INTV_ID varchar2(20 char) not null,
        AGENT_ID varchar2(20 char),
        APLCNT_NO varchar2(20 char) not null,
        INTV_TYPE_CD varchar2(30 char) not null,
        MATCH_STAT varchar2(20 char) not null,
        SCHD_NO varchar2(30 char) not null,
        STRT_DT timestamp not null,
        END_DT timestamp,
        PLACE_NM varchar2(100 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_INTV_SCHD primary key (INTV_ID)
    );

    create table ITV_EXP_INTV_SCHD_INTVR (
        INTV_ID varchar2(20 char) not null,
        USR_ID varchar2(75 char) not null,
        ATND_YN varchar2(1 char),
        LAST_ATND_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_INTV_SCHD_INTVR primary key (INTV_ID, USR_ID)
    );

    create table ITV_EXP_INTV_SESS (
        INTV_SESS_ID varchar2(20 char) not null,
        INTV_ID varchar2(20 char) not null,
        SESS_STAT varchar2(20 char) not null,
        MAIN_INTVR_ID varchar2(75 char),
        STT_MODEL_NM varchar2(100 char),
        STRT_DT timestamp,
        STRT_ID varchar2(75 char),
        END_DT timestamp,
        END_ID varchar2(75 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_INTV_SESS primary key (INTV_SESS_ID)
    );

    create table ITV_EXP_INTV_UTTR (
        UTTR_ID varchar2(20 char) not null,
        INTV_SESS_ID varchar2(20 char) not null,
        QST_ID varchar2(20 char),
        TRNSCR_SRC varchar2(10 char) not null,
        SEQ number(10,0) not null,
        SPKR varchar2(20 char) not null,
        SPKR_MTHD varchar2(20 char),
        RAW_TXT varchar2(1000 char),
        RFN_TXT varchar2(1000 char),
        STRT_OFST_MS number(10),
        END_OFST_MS number(10),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_INTV_UTTR primary key (UTTR_ID)
    );

    create table ITV_EXP_JD_MST (
        JD_ID varchar2(20 char) not null,
        JOB_NO varchar2(30 char) not null,
        DEPT_CD varchar2(120 char),
        DEPT_NM varchar2(300 char),
        LRG_JOB_CD varchar2(30 char),
        LRG_JOB_NM varchar2(100 char),
        MID_JOB_CD varchar2(30 char),
        MID_JOB_NM varchar2(100 char),
        SML_JOB_CD varchar2(30 char),
        SML_JOB_NM varchar2(100 char),
        RESP_TXT varchar2(4000 byte),
        NEED_CMPTNC_TXT varchar2(4000 byte),
        PREF_CMPTNC_TXT varchar2(4000 byte),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_JD_MST primary key (JD_ID)
    );

    create table ITV_EXP_MAIL_SEND (
        INTV_ID varchar2(20 char) not null,
        USR_ID varchar2(75 char) not null,
        SEND_STAT varchar2(20 char) not null,
        RCPT_EMAIL varchar2(200 char),
        RCPT_EMAIL_ENC varchar2(300 char),
        RCPT_EMAIL_HASH varchar2(300 char),
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp,
        NEXT_ATMPT_DT timestamp,
        FAIL_RSN varchar2(1000 char),
        SEND_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_MAIL_SEND primary key (INTV_ID, USR_ID)
    );

    create table ITV_EXP_PRE_RPT (
        PRE_RPT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        CUR_YN varchar2(1 char) not null,
        GEN_STAT varchar2(20 char) not null,
        CRT_CAUSE varchar2(30 char) not null,
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp not null,
        NEXT_ATMPT_DT timestamp,
        CONT clob,
        FAIL_RSN varchar2(1000 char),
        AI_MODEL_NM varchar2(100 char),
        PROMPT_VER varchar2(30 char),
        GEN_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_PRE_RPT primary key (PRE_RPT_ID)
    );

    create table ITV_EXP_PRE_RPT_ATCH (
        PRE_RPT_ID varchar2(20 char) not null,
        ATCH_ID varchar2(20 char) not null,
        USE_STAT varchar2(20 char) not null,
        FILE_NM varchar2(255 char) not null,
        USED_EXTR_RND number(5),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_PRE_RPT_ATCH primary key (PRE_RPT_ID, ATCH_ID)
    );

    create table ITV_EXP_QST_ASK (
        ASK_MARK_ID varchar2(20 char) not null,
        USR_ID varchar2(75 char) not null,
        QST_ID varchar2(20 char),
        RCMD_ID varchar2(20 char),
        ASK_SEQ number(10,0),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_QST_ASK primary key (ASK_MARK_ID)
    );

    create table ITV_EXP_QST_DTL (
        QST_ID varchar2(20 char) not null,
        QST_SET_ID varchar2(20 char) not null,
        PRNT_QST_ID varchar2(20 char),
        QST_TYPE_ID varchar2(20 char),
        DFLT_QST_ID varchar2(20 char),
        COPY_FROM_QST_ID varchar2(20 char),
        FLBK_YN varchar2(1 char) not null,
        SEQ number(3) not null,
        QST_TYPE_NM varchar2(100 char),
        QST_TYPE_PRIO number(10,0),
        QST_TXT varchar2(1000 char) not null,
        FIRST_QST_SCORE number(3),
        EXPT_ANS_TYPE varchar2(400 char),
        EVAL_GUIDE varchar2(1000 char),
        RATNL varchar2(1000 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_QST_DTL primary key (QST_ID)
    );

    create table ITV_EXP_QST_MST (
        QST_SET_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        AGENT_ID varchar2(20 char) not null,
        PERSONA_ID varchar2(20 char),
        DFLT_QST_SET_ID varchar2(20 char),
        BASE_QST_SET_ID varchar2(20 char),
        PRE_RPT_ID varchar2(20 char),
        TYPE_RPT_ID varchar2(20 char),
        CUR_YN varchar2(1 char) not null,
        GEN_RSLT varchar2(20 char) not null,
        CRT_CAUSE varchar2(30 char) not null,
        REGEN_SCOPE varchar2(20 char) not null,
        TRGT_QST_CNT number(2) not null,
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp not null,
        NEXT_ATMPT_DT timestamp,
        FAIL_RSN varchar2(1000 char),
        AI_MODEL_NM varchar2(100 char),
        PROMPT_VER varchar2(30 char),
        GEN_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_QST_MST primary key (QST_SET_ID)
    );

    create table ITV_EXP_TYPE_RPT (
        TYPE_RPT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        AGENT_ID varchar2(20 char) not null,
        PRE_RPT_ID varchar2(20 char),
        CUR_YN varchar2(1 char) not null,
        GEN_STAT varchar2(20 char) not null,
        CRT_CAUSE varchar2(30 char) not null,
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp not null,
        NEXT_ATMPT_DT timestamp,
        FAIL_RSN varchar2(1000 char),
        SUMM_ITM clob,
        CHK_PNT clob,
        CARR_SUMM clob,
        AI_MODEL_NM varchar2(100 char),
        PROMPT_VER varchar2(30 char),
        GEN_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_EXP_TYPE_RPT primary key (TYPE_RPT_ID)
    );

    create table ITV_FLW_SET (
        AGENT_ID varchar2(20 char) not null,
        GEN_GUIDE clob not null,
        RCMD_CNT number(1) not null,
        BAN_QST varchar2(1000 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_FLW_SET primary key (AGENT_ID)
    );

    create table ITV_GEN_REQ (
        GEN_REQ_ID varchar2(20 char) not null,
        RECRT_ID varchar2(20 char),
        APLCNT_NO varchar2(20 char) not null,
        TRACK varchar2(20 char) not null,
        REQ_TYPE varchar2(20 char) not null,
        INTV_TYPE_CD varchar2(30 char),
        TRGT_ID varchar2(20 char),
        PRIO number(2) not null,
        REQ_CAUSE varchar2(30 char) not null,
        REQ_GRP_ID varchar2(20 char),
        STRT_DT timestamp not null,
        REQ_STAT varchar2(20 char) not null,
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp,
        FAIL_RSN varchar2(1000 char),
        END_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_GEN_REQ primary key (GEN_REQ_ID)
    );

    create table ITV_NEW_APLCNT_ACT (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        CTGR_CD varchar2(20 char),
        CTGR varchar2(20 char),
        ACT_TYPE varchar2(30 char),
        STRT_YYYYMM varchar2(6 char),
        END_YYYYMM varchar2(6 char),
        ACT_NM varchar2(200 char),
        ACT_DTL clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_ACT primary key (RECRT_ID, APLCNT_NO, SEQ)
    );

    create table ITV_NEW_APLCNT_AWD (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        AWD_TYPE varchar2(20 char),
        AWD_YYYYMM varchar2(6 char),
        AWD_NM varchar2(200 char),
        AWD_ORG varchar2(100 char),
        AWD_DTL clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_AWD primary key (RECRT_ID, APLCNT_NO, SEQ)
    );

    create table ITV_NEW_APLCNT_CARR (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        CMPNY_NM varchar2(100 char),
        EMPL_YN varchar2(1 char),
        ENTR_YYYYMM varchar2(6 char),
        RETR_YYYYMM varchar2(6 char),
        DEPT varchar2(100 char),
        POS varchar2(50 char),
        JOB_DUTY varchar2(100 char),
        LOC varchar2(100 char),
        INTERN_YN varchar2(1 char),
        CARR_DTL clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_CARR primary key (RECRT_ID, APLCNT_NO, SEQ)
    );

    create table ITV_NEW_APLCNT_CERT (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        CTGR varchar2(20 char),
        CERT_NM varchar2(100 char),
        CERT_GRD varchar2(30 char),
        SCORE number(6,1),
        MAX_SCORE number(6,1),
        ACQ_DT timestamp,
        CERT_NO varchar2(50 char),
        TEST_LOC varchar2(100 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_CERT primary key (RECRT_ID, APLCNT_NO, SEQ)
    );

    create table ITV_NEW_APLCNT_CRS (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        CRS_TYPE varchar2(20 char),
        SCHL_GRD number(2),
        CRS_YYYY number(4),
        SEM varchar2(10 char),
        CRS_NM varchar2(100 char),
        CRDT number(3,1),
        GRD varchar2(5 char),
        RMK varchar2(200 char),
        SCHL_NM varchar2(100 char),
        MAJOR_FIELD varchar2(50 char),
        MAJOR_NM varchar2(100 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_CRS primary key (RECRT_ID, APLCNT_NO, SEQ)
    );

    create table ITV_NEW_APLCNT_EDU (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        SEQ number(10,0) not null,
        EDU_LVL varchar2(30 char),
        ADMS_YYYYMM varchar2(6 char),
        GRDT_YYYYMM varchar2(6 char),
        GRDT_STAT varchar2(20 char),
        SCHL_CD varchar2(20 char),
        SCHL_NM varchar2(100 char),
        APLY_EDU_YN varchar2(1 char),
        MAJOR_FIELD varchar2(50 char),
        MAJOR_NM varchar2(100 char),
        COLG_NM varchar2(100 char),
        GPA_MAX number(3,2),
        GPA_EARN number(3,2),
        GPA_CONV number(5,2),
        ACAD_NOTE clob,
        GRAD_DTL_MAJOR varchar2(100 char),
        GRAD_THESIS_TITLE varchar2(300 char),
        ADVSR varchar2(50 char),
        ADVSR_ENC varchar2(300 char),
        ADVSR_HASH varchar2(300 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_EDU primary key (RECRT_ID, APLCNT_NO, SEQ)
    );

    create table ITV_NEW_APLCNT_ESSAY (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        ESSAY_TOPIC_1 varchar2(500 char),
        ESSAY_1 clob,
        ESSAY_TOPIC_2 varchar2(500 char),
        ESSAY_2 clob,
        ESSAY_TOPIC_3 varchar2(500 char),
        ESSAY_3 clob,
        ESSAY_TOPIC_4 varchar2(500 char),
        ESSAY_4 clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_ESSAY primary key (RECRT_ID, APLCNT_NO)
    );

    create table ITV_NEW_APLCNT_INFO (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        PROG_STAGE varchar2(50 char),
        PASS_STAT varchar2(50 char),
        APLY_DIV_1 varchar2(50 char),
        JOB_GRP_1 varchar2(50 char),
        MAJOR_FIELD varchar2(50 char),
        DSRD_JOB_1 varchar2(50 char),
        DSRD_JOB_2 varchar2(50 char),
        DSRD_JOB_3 varchar2(50 char),
        DSRD_RGN_1 varchar2(50 char),
        DSRD_RGN_2 varchar2(50 char),
        DSRD_RGN_3 varchar2(50 char),
        HOBBY_SKILL varchar2(200 char),
        RSPCT_PERSON varchar2(100 char),
        RSPCT_RSN clob,
        TEST_TYPE varchar2(50 char),
        JOB_POST_NO varchar2(50 char),
        FINAL_EDU varchar2(50 char),
        APLY_EDU varchar2(50 char),
        ADMS_YYYYMM varchar2(6 char),
        GRDT_YYYYMM varchar2(6 char),
        GRDT_STAT varchar2(20 char),
        SCHL_NM varchar2(100 char),
        MAJOR_NM varchar2(100 char),
        COLG_NM varchar2(100 char),
        GPA_MAX number(3,2),
        GPA_EARN number(3,2),
        GPA_CONV number(5,2),
        ACAD_NOTE clob,
        GRAD_DTL_MAJOR varchar2(100 char),
        GRAD_THESIS_TITLE varchar2(300 char),
        ADVSR varchar2(50 char),
        ADVSR_ENC varchar2(300 char),
        ADVSR_HASH varchar2(300 char),
        MAJOR_CRDT number(5,1),
        MAJOR_GPA_AVG number(5,2),
        MAJOR_GPA_MAX number(5,2),
        MAJOR_GPA_CONV number(5,2),
        LBRL_CRDT number(5,1),
        LBRL_GPA_AVG number(5,2),
        LBRL_GPA_MAX number(5,2),
        LBRL_GPA_CONV number(5,2),
        TOT_CRDT number(5,1),
        TOT_GPA_AVG number(5,2),
        TOT_GPA_MAX number(5,2),
        TOT_GPA_CONV number(5,2),
        MAIN_ACT clob,
        MIL_SVC_STAT varchar2(20 char),
        MIL_EXMP_TYPE varchar2(20 char),
        MIL_EXMP_RSN varchar2(200 char),
        MIL_BRANCH varchar2(20 char),
        MIL_DSCHG_TYPE varchar2(20 char),
        MIL_DSCHG_RANK varchar2(20 char),
        MIL_ENLST_DT timestamp,
        MIL_DSCHG_DT timestamp,
        REQD_LANG varchar2(100 char),
        REQD_LANG_TEST_DT timestamp,
        REQD_LANG_GRD varchar2(30 char),
        REQD_LANG_TEST_LOC varchar2(100 char),
        REQD_LANG_CERT_NO varchar2(50 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_INFO primary key (RECRT_ID, APLCNT_NO)
    );

    create table ITV_NEW_APLCNT_MST (
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        APLCNT_TYPE varchar2(30 char),
        NM varchar2(50 char) not null,
        NM_ENC varchar2(300 char),
        NM_HASH varchar2(300 char),
        CMPNY_NM varchar2(100 char),
        RECRT_YYYY number(4),
        RECRT_CTGR varchar2(50 char),
        RECRT_RND varchar2(20 char),
        APLY_DIV varchar2(50 char),
        JOB_GRP varchar2(50 char),
        JOB_CTGR varchar2(50 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_MST primary key (RECRT_ID, APLCNT_NO)
    );

    create table ITV_NEW_APLCNT_SCHD (
        RECRT_ID varchar2(20 char) not null,
        INTV_TYPE_CD varchar2(30 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        GRP_CD varchar2(30 char) not null,
        INTV_SEQ number(5) not null,
        TIME_SLOT varchar2(10 char),
        FILE_APLCNT_NM varchar2(50 char),
        FILE_APLCNT_NM_ENC varchar2(300 char),
        FILE_APLCNT_NM_HASH varchar2(300 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_APLCNT_SCHD primary key (RECRT_ID, INTV_TYPE_CD, APLCNT_NO)
    );

    create table ITV_NEW_INTVR_GRP (
        RECRT_ID varchar2(20 char) not null,
        INTV_TYPE_CD varchar2(30 char) not null,
        GRP_CD varchar2(30 char) not null,
        INTV_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_INTVR_GRP primary key (RECRT_ID, INTV_TYPE_CD, GRP_CD)
    );

    create table ITV_NEW_INTVR_SCHD (
        RECRT_ID varchar2(20 char) not null,
        INTV_TYPE_CD varchar2(30 char) not null,
        GRP_CD varchar2(30 char) not null,
        USR_ID varchar2(75 char) not null,
        ATND_YN varchar2(1 char),
        LAST_ATND_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_INTVR_SCHD primary key (RECRT_ID, INTV_TYPE_CD, GRP_CD, USR_ID)
    );

    create table ITV_NEW_JD_MST (
        JD_ID varchar2(20 char) not null,
        APLY_DIV varchar2(50 char),
        JOB_CTGR varchar2(50 char),
        JOB_DSCR_TXT varchar2(1000 char),
        RESP_TXT clob,
        RCMD_CRS_TXT clob,
        NEED_CMPTNC_TXT clob,
        PREF_CMPTNC_TXT clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_JD_MST primary key (JD_ID)
    );

    create table ITV_NEW_PRE_RPT (
        PRE_RPT_ID varchar2(20 char) not null,
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        CUR_YN varchar2(1 char) not null,
        GEN_STAT varchar2(20 char) not null,
        CRT_CAUSE varchar2(30 char) not null,
        REGEN_NEED_YN varchar2(1 char) not null,
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp not null,
        NEXT_ATMPT_DT timestamp,
        CONT clob,
        FAIL_RSN varchar2(1000 char),
        AI_MODEL_NM varchar2(100 char),
        PROMPT_VER varchar2(30 char),
        GEN_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_PRE_RPT primary key (PRE_RPT_ID)
    );

    create table ITV_NEW_QST_ASK (
        QST_ID varchar2(20 char) not null,
        USR_ID varchar2(75 char) not null,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_QST_ASK primary key (QST_ID, USR_ID)
    );

    create table ITV_NEW_QST_DTL (
        QST_ID varchar2(20 char) not null,
        QST_SET_ID varchar2(20 char) not null,
        PRNT_QST_ID varchar2(20 char),
        QST_TYPE_ID varchar2(20 char),
        DFLT_QST_ID varchar2(20 char),
        COPY_FROM_QST_ID varchar2(20 char),
        FLBK_YN varchar2(1 char) not null,
        SEQ number(3) not null,
        QST_TYPE_NM varchar2(100 char),
        QST_TYPE_PRIO number(10,0),
        QST_TXT varchar2(1000 char) not null,
        FIRST_QST_SCORE number(3),
        EXPT_ANS_TYPE varchar2(400 char),
        EVAL_GUIDE varchar2(1000 char),
        RATNL varchar2(1000 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_QST_DTL primary key (QST_ID)
    );

    create table ITV_NEW_QST_MST (
        QST_SET_ID varchar2(20 char) not null,
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        AGENT_ID varchar2(20 char) not null,
        PERSONA_ID varchar2(20 char),
        DFLT_QST_SET_ID varchar2(20 char),
        BASE_QST_SET_ID varchar2(20 char),
        PRE_RPT_ID varchar2(20 char),
        TYPE_RPT_ID varchar2(20 char),
        CUR_YN varchar2(1 char) not null,
        GEN_RSLT varchar2(20 char) not null,
        CRT_CAUSE varchar2(30 char) not null,
        REGEN_SCOPE varchar2(20 char) not null,
        REGEN_NEED_YN varchar2(1 char) not null,
        TRGT_QST_CNT number(3) not null,
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp not null,
        NEXT_ATMPT_DT timestamp,
        FAIL_RSN varchar2(1000 char),
        AI_MODEL_NM varchar2(100 char),
        PROMPT_VER varchar2(30 char),
        GEN_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_QST_MST primary key (QST_SET_ID)
    );

    create table ITV_NEW_RECRT_MST (
        RECRT_ID varchar2(20 char) not null,
        STAT varchar2(20 char) not null,
        RECRT_NM varchar2(60 char) not null,
        INTV_STRT_DT date,
        INTV_END_DT date,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_RECRT_MST primary key (RECRT_ID)
    );

    create table ITV_NEW_TYPE_RPT (
        TYPE_RPT_ID varchar2(20 char) not null,
        RECRT_ID varchar2(20 char) not null,
        APLCNT_NO varchar2(20 char) not null,
        AGENT_ID varchar2(20 char) not null,
        PRE_RPT_ID varchar2(20 char),
        CUR_YN varchar2(1 char) not null,
        GEN_STAT varchar2(20 char) not null,
        CRT_CAUSE varchar2(30 char) not null,
        REGEN_NEED_YN varchar2(1 char) not null,
        ATMPT_CNT number(3) not null,
        LAST_ATMPT_DT timestamp not null,
        NEXT_ATMPT_DT timestamp,
        FAIL_RSN varchar2(1000 char),
        SUMM_ITM clob,
        CHK_PNT clob,
        CARR_SUMM clob,
        AI_MODEL_NM varchar2(100 char),
        PROMPT_VER varchar2(30 char),
        GEN_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_NEW_TYPE_RPT primary key (TYPE_RPT_ID)
    );

    create table ITV_PERM_ASGN (
        PERM_ASGN_ID varchar2(20 char) not null,
        PERM_CD varchar2(30 char) not null,
        USR_ID varchar2(75 char),
        DEPT_CD varchar2(120 char),
        GRANT_SRC varchar2(30 char) not null,
        STRT_DT timestamp not null,
        END_DT timestamp,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_PERM_ASGN primary key (PERM_ASGN_ID)
    );

    create table ITV_PERM_MST (
        PERM_CD varchar2(30 char) not null,
        USE_YN varchar2(1 char) not null,
        PERM_NM varchar2(100 char) not null,
        DSCR varchar2(1000 char),
        SORT_SEQ number(10,0) not null,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_PERM_MST primary key (PERM_CD)
    );

    create table ITV_PERSONA_MST (
        PERSONA_ID varchar2(20 char) not null,
        USE_YN varchar2(1 char) not null,
        PERSONA_NM varchar2(100 char) not null,
        DSCR varchar2(1000 char) not null,
        INTV_STYLE varchar2(1000 char) not null,
        QST_LEN varchar2(10 char) not null,
        FLW_GUIDE varchar2(1000 char),
        GUARD_RULE varchar2(1000 char),
        BADGE_TONE varchar2(30 char) not null,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_PERSONA_MST primary key (PERSONA_ID)
    );

    create table ITV_PROMPT_MST (
        PROMPT_ID varchar2(20 char) not null,
        TASK_ID varchar2(50 char) not null,
        APLCNT_TYPE varchar2(50 char),
        DTL_TYPE varchar2(50 char),
        INTV_TYPE varchar2(50 char),
        SYSTEM_PROMPT clob,
        USR_PROMPT clob,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_PROMPT_MST primary key (PROMPT_ID)
    );

    create table ITV_QST_GEN_SET (
        AGENT_ID varchar2(20 char) not null,
        MAX_QST_CNT number(2) not null,
        EXPT_FLW_CNT number(1) not null,
        BAN_QST varchar2(1000 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_QST_GEN_SET primary key (AGENT_ID)
    );

    create table ITV_QST_TYPE (
        QST_TYPE_ID varchar2(20 char) not null,
        AGENT_ID varchar2(20 char) not null,
        USE_YN varchar2(1 char) not null,
        FILL_ONLY_YN varchar2(1 char) not null,
        SORT_SEQ number(10,0) not null,
        PRIO_RANK number(10,0) not null,
        GRP_NM varchar2(50 char),
        QST_TYPE_NM varchar2(100 char) not null,
        DSCR varchar2(500 char) not null,
        PURP varchar2(200 char),
        GEN_CRIT clob not null,
        TRGT_TYPE varchar2(10 char) not null,
        TRGT_RULE varchar2(1000 char),
        UNSURE_ACTN varchar2(10 char) not null,
        QST_EXMPL varchar2(1000 char),
        FLBK_QST varchar2(500 char),
        BAN_QST varchar2(1000 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_QST_TYPE primary key (QST_TYPE_ID)
    );

    create table ITV_RPT_ITM (
        RPT_ITM_ID varchar2(20 char) not null,
        AGENT_ID varchar2(20 char) not null,
        SORT_SEQ number(10,0) not null,
        ITM_NM varchar2(100 char) not null,
        DSCR varchar2(500 char),
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_RPT_ITM primary key (RPT_ITM_ID)
    );

    create table ITV_RPT_SET (
        AGENT_ID varchar2(20 char) not null,
        GOOD_INCL_YN varchar2(1 char) not null,
        WEAK_INCL_YN varchar2(1 char) not null,
        UNKN_INCL_YN varchar2(1 char) not null,
        QUOTE_INCL_YN varchar2(1 char) not null,
        WRT_GUIDE clob not null,
        REG_ID varchar2(75 char) not null,
        REG_DT timestamp not null,
        UPD_ID varchar2(75 char) not null,
        UPD_DT timestamp not null,
        DEL_YN varchar2(1 char) not null,
        constraint PK_ITV_RPT_SET primary key (AGENT_ID)
    );
create index IX_ITV_AGENT_MST_01 on ITV_AGENT_MST (APLCNT_TYPE);
create index IX_ITV_EXP_APLCNT_ATCH_03 on ITV_EXP_APLCNT_ATCH (APLCNT_NO, SEQ);
create index IX_ITV_EXP_APLCNT_IMP_01 on ITV_EXP_APLCNT_IMP (REG_DT);
create index IX_ITV_EXP_APLCNT_IMP_RSLT_01 on ITV_EXP_APLCNT_IMP_RSLT (APLCNT_NO);
create index IX_ITV_EXP_FLW_RCMD_01 on ITV_EXP_FLW_RCMD (INTV_SESS_ID, AGENT_RCMD_KEY);
create index IX_ITV_EXP_FLW_RCMD_02 on ITV_EXP_FLW_RCMD (UTTR_ID);
create index IX_ITV_EXP_FLW_RCMD_03 on ITV_EXP_FLW_RCMD (QST_ID);
create index IX_ITV_EXP_FLW_RCMD_04 on ITV_EXP_FLW_RCMD (PREP_QST_ID);
create index IX_ITV_EXP_INTV_RPT_01 on ITV_EXP_INTV_RPT (RPT_STAT, NEXT_ATMPT_DT);
create index IX_ITV_EXP_INTV_SCHD_01 on ITV_EXP_INTV_SCHD (SCHD_NO);
create index IX_ITV_EXP_INTV_SCHD_02 on ITV_EXP_INTV_SCHD (APLCNT_NO, MATCH_STAT, STRT_DT);
create index IX_ITV_EXP_INTV_SCHD_03 on ITV_EXP_INTV_SCHD (STRT_DT);
create index IX_ITV_EXP_INTV_SCHD_04 on ITV_EXP_INTV_SCHD (AGENT_ID);
create index IX_ITV_EXP_INTV_SCHD_INTVR_01 on ITV_EXP_INTV_SCHD_INTVR (USR_ID);
create index IX_ITV_EXP_INTV_SESS_01 on ITV_EXP_INTV_SESS (INTV_ID);
create index IX_ITV_EXP_INTV_UTTR_01 on ITV_EXP_INTV_UTTR (INTV_SESS_ID, TRNSCR_SRC, SEQ);
create index IX_ITV_EXP_INTV_UTTR_02 on ITV_EXP_INTV_UTTR (QST_ID);
create index IX_ITV_EXP_JD_MST_01 on ITV_EXP_JD_MST (JOB_NO);
create index IX_ITV_EXP_MAIL_SEND_01 on ITV_EXP_MAIL_SEND (SEND_STAT, NEXT_ATMPT_DT);
create index IX_ITV_EXP_PRE_RPT_01 on ITV_EXP_PRE_RPT (APLCNT_NO);
create index IX_ITV_EXP_PRE_RPT_02 on ITV_EXP_PRE_RPT (GEN_STAT, NEXT_ATMPT_DT);
create index IX_ITV_EXP_PRE_RPT_ATCH_01 on ITV_EXP_PRE_RPT_ATCH (ATCH_ID);
create index IX_ITV_EXP_QST_ASK_03 on ITV_EXP_QST_ASK (USR_ID, QST_ID);
create index IX_ITV_EXP_QST_ASK_04 on ITV_EXP_QST_ASK (USR_ID, RCMD_ID);
create index IX_ITV_EXP_QST_ASK_01 on ITV_EXP_QST_ASK (QST_ID);
create index IX_ITV_EXP_QST_ASK_02 on ITV_EXP_QST_ASK (RCMD_ID);
create index IX_ITV_EXP_QST_DTL_01 on ITV_EXP_QST_DTL (QST_SET_ID, PRNT_QST_ID, SEQ);
create index IX_ITV_EXP_QST_DTL_02 on ITV_EXP_QST_DTL (PRNT_QST_ID);
create index IX_ITV_EXP_QST_DTL_03 on ITV_EXP_QST_DTL (COPY_FROM_QST_ID);
create index IX_ITV_EXP_QST_DTL_05 on ITV_EXP_QST_DTL (DFLT_QST_ID);
create index IX_ITV_EXP_QST_DTL_04 on ITV_EXP_QST_DTL (QST_TYPE_ID);
create index IX_ITV_EXP_QST_MST_01 on ITV_EXP_QST_MST (APLCNT_NO, AGENT_ID);
create index IX_ITV_EXP_QST_MST_02 on ITV_EXP_QST_MST (AGENT_ID);
create index IX_ITV_EXP_QST_MST_03 on ITV_EXP_QST_MST (GEN_RSLT, NEXT_ATMPT_DT);
create index IX_ITV_EXP_QST_MST_04 on ITV_EXP_QST_MST (PRE_RPT_ID);
create index IX_ITV_EXP_QST_MST_05 on ITV_EXP_QST_MST (TYPE_RPT_ID);
create index IX_ITV_EXP_QST_MST_06 on ITV_EXP_QST_MST (BASE_QST_SET_ID);
create index IX_ITV_EXP_QST_MST_07 on ITV_EXP_QST_MST (PERSONA_ID);
create index IX_ITV_EXP_QST_MST_08 on ITV_EXP_QST_MST (DFLT_QST_SET_ID);
create index IX_ITV_EXP_TYPE_RPT_01 on ITV_EXP_TYPE_RPT (APLCNT_NO);
create index IX_ITV_EXP_TYPE_RPT_02 on ITV_EXP_TYPE_RPT (AGENT_ID);
create index IX_ITV_EXP_TYPE_RPT_03 on ITV_EXP_TYPE_RPT (PRE_RPT_ID);
create index IX_ITV_EXP_TYPE_RPT_04 on ITV_EXP_TYPE_RPT (GEN_STAT, NEXT_ATMPT_DT);
create index IX_ITV_GEN_REQ_01 on ITV_GEN_REQ (REQ_STAT, STRT_DT);
create index IX_ITV_GEN_REQ_02 on ITV_GEN_REQ (TRGT_ID);
create index IX_ITV_GEN_REQ_03 on ITV_GEN_REQ (TRACK, APLCNT_NO);
create index IX_ITV_NEW_APLCNT_ACT_01 on ITV_NEW_APLCNT_ACT (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_AWD_01 on ITV_NEW_APLCNT_AWD (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_CARR_01 on ITV_NEW_APLCNT_CARR (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_CERT_01 on ITV_NEW_APLCNT_CERT (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_CRS_01 on ITV_NEW_APLCNT_CRS (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_EDU_01 on ITV_NEW_APLCNT_EDU (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_ESSAY_01 on ITV_NEW_APLCNT_ESSAY (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_INFO_01 on ITV_NEW_APLCNT_INFO (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_MST_01 on ITV_NEW_APLCNT_MST (RECRT_ID, REG_DT);
create index IX_ITV_NEW_APLCNT_SCHD_01 on ITV_NEW_APLCNT_SCHD (RECRT_ID, INTV_TYPE_CD, GRP_CD, INTV_SEQ);
create index IX_ITV_NEW_INTVR_SCHD_01 on ITV_NEW_INTVR_SCHD (USR_ID);
create index IX_ITV_NEW_JD_MST_01 on ITV_NEW_JD_MST (APLY_DIV, JOB_CTGR);
create index IX_ITV_NEW_PRE_RPT_01 on ITV_NEW_PRE_RPT (RECRT_ID, APLCNT_NO);
create index IX_ITV_NEW_PRE_RPT_02 on ITV_NEW_PRE_RPT (GEN_STAT, NEXT_ATMPT_DT);
create index IX_ITV_NEW_QST_ASK_01 on ITV_NEW_QST_ASK (USR_ID);
create index IX_ITV_NEW_QST_DTL_01 on ITV_NEW_QST_DTL (QST_SET_ID, PRNT_QST_ID, SEQ);
create index IX_ITV_NEW_QST_DTL_02 on ITV_NEW_QST_DTL (PRNT_QST_ID);
create index IX_ITV_NEW_QST_DTL_03 on ITV_NEW_QST_DTL (COPY_FROM_QST_ID);
create index IX_ITV_NEW_QST_DTL_04 on ITV_NEW_QST_DTL (DFLT_QST_ID);
create index IX_ITV_NEW_QST_DTL_05 on ITV_NEW_QST_DTL (QST_TYPE_ID);
create index IX_ITV_NEW_QST_MST_01 on ITV_NEW_QST_MST (RECRT_ID, AGENT_ID, APLCNT_NO);
create index IX_ITV_NEW_QST_MST_02 on ITV_NEW_QST_MST (AGENT_ID);
create index IX_ITV_NEW_QST_MST_03 on ITV_NEW_QST_MST (GEN_RSLT, NEXT_ATMPT_DT);
create index IX_ITV_NEW_QST_MST_04 on ITV_NEW_QST_MST (PRE_RPT_ID);
create index IX_ITV_NEW_QST_MST_05 on ITV_NEW_QST_MST (TYPE_RPT_ID);
create index IX_ITV_NEW_QST_MST_06 on ITV_NEW_QST_MST (BASE_QST_SET_ID);
create index IX_ITV_NEW_QST_MST_07 on ITV_NEW_QST_MST (PERSONA_ID);
create index IX_ITV_NEW_QST_MST_08 on ITV_NEW_QST_MST (DFLT_QST_SET_ID);
create index IX_ITV_NEW_RECRT_MST_01 on ITV_NEW_RECRT_MST (STAT, INTV_END_DT);
create index IX_ITV_NEW_TYPE_RPT_01 on ITV_NEW_TYPE_RPT (RECRT_ID, APLCNT_NO);
create index IX_ITV_NEW_TYPE_RPT_02 on ITV_NEW_TYPE_RPT (AGENT_ID);
create index IX_ITV_NEW_TYPE_RPT_03 on ITV_NEW_TYPE_RPT (PRE_RPT_ID);
create index IX_ITV_NEW_TYPE_RPT_04 on ITV_NEW_TYPE_RPT (GEN_STAT, NEXT_ATMPT_DT);
create index IX_ITV_PERM_ASGN_01 on ITV_PERM_ASGN (USR_ID);
create index IX_ITV_PERM_ASGN_02 on ITV_PERM_ASGN (DEPT_CD);
create index IX_ITV_QST_TYPE_01 on ITV_QST_TYPE (AGENT_ID, SORT_SEQ);
create index IX_ITV_RPT_ITM_01 on ITV_RPT_ITM (AGENT_ID, SORT_SEQ);
