-- 면접 지원 백엔드 Oracle 스키마.
-- 이 파일은 자동 생성된다. 직접 고치지 말고 엔티티를 고친 뒤 ./gradlew generateOracleSchema 를 실행한다.
-- 운영 DB 에 이미 테이블이 있으면 이 파일을 통째로 실행하지 말고, 바뀐 부분만 ALTER 문으로 옮긴다(docs/database.md).

create sequence common_sequence start with 1 increment by  1;
create sequence iv_ai_evaluation_seq start with 1 increment by  1;
create sequence iv_ai_job_seq start with 1 increment by  1;
create sequence iv_briefing_seq start with 1 increment by  1;
create sequence iv_candidate_seq start with 1 increment by  1;
create sequence iv_eval_criterion_seq start with 1 increment by  1;
create sequence iv_evaluation_seq start with 1 increment by  1;
create sequence iv_ex_attach_seq start with 1 increment by  1;
create sequence iv_ex_interview_seq start with 1 increment by  1;
create sequence iv_ex_qset_seq start with 1 increment by  1;
create sequence iv_ex_sync_seq start with 1 increment by  1;
create sequence iv_ex_table_seq start with 1 increment by  1;
create sequence iv_follow_up_seq start with 1 increment by  1;
create sequence iv_follow_up_setting_seq start with 1 increment by  1;
create sequence iv_interview_assignee_seq start with 1 increment by  1;
create sequence iv_interview_kind_seq start with 1 increment by  1;
create sequence iv_interview_seq start with 1 increment by  1;
create sequence iv_job_posting_seq start with 1 increment by  1;
create sequence iv_mail_delivery_seq start with 1 increment by  1;
create sequence iv_my_memo_seq start with 1 increment by  1;
create sequence iv_my_qset_seq start with 1 increment by  1;
create sequence iv_ng_file_seq start with 1 increment by  1;
create sequence iv_ng_group_seq start with 1 increment by  1;
create sequence iv_ng_qset_seq start with 1 increment by  1;
create sequence iv_ng_regen_plan_seq start with 1 increment by  1;
create sequence iv_qtype_condition_seq start with 1 increment by  1;
create sequence iv_question_bank_seq start with 1 increment by  1;
create sequence iv_question_feedback_seq start with 1 increment by  1;
create sequence iv_question_seq start with 1 increment by  1;
create sequence iv_question_setting_seq start with 1 increment by  1;
create sequence iv_question_type_seq start with 1 increment by  1;
create sequence iv_recruit_type_seq start with 1 increment by  1;
create sequence iv_recruitment_seq start with 1 increment by  1;
create sequence iv_report_item_seq start with 1 increment by  1;
create sequence iv_report_seq start with 1 increment by  1;
create sequence iv_report_setting_seq start with 1 increment by  1;
create sequence iv_room_event_seq start with 1 increment by  1;
create sequence iv_room_seq start with 1 increment by  1;
create sequence iv_upload_batch_seq start with 1 increment by  1;
create sequence iv_upload_error_seq start with 1 increment by  1;
create sequence iv_user_account_seq start with 1 increment by  1;
create sequence iv_utterance_seq start with 1 increment by  1;

    create table common_code (
       code varchar2(30 char) not null,
        group_code varchar2(30 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char),
        description varchar2(1000 char),
        is_enabled varchar2(1 char) not null,
        extra_value_1 varchar2(1000 char),
        extra_value_2 varchar2(1000 char),
        extra_value_3 varchar2(1000 char),
        code_name varchar2(100 char) not null,
        sort_order number(10,0) not null,
        badge_tone varchar2(20 char),
        updated_at timestamp,
        updated_by varchar2(30 char),
        primary key (code, group_code)
    );

    create table common_code_group (
       group_code varchar2(30 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char),
        description varchar2(1000 char),
        group_name varchar2(100 char) not null,
        sort_order number(10,0) not null,
        primary key (group_code)
    );

    create table iv_ai_evaluation (
       id number(19,0) not null,
        generated_at timestamp,
        interview_id number(19,0) not null,
        model_name varchar2(100 char),
        overall_comment clob,
        scores_json clob,
        primary key (id)
    );

    create table iv_ai_job (
       id number(19,0) not null,
        created_at timestamp not null,
        error_code varchar2(50 char),
        error_message varchar2(1000 char),
        finished_at timestamp,
        interview_id number(19,0) not null,
        payload varchar2(1000 char),
        started_at timestamp,
        status varchar2(20 char) not null,
        job_type varchar2(20 char) not null,
        worker_id varchar2(100 char),
        primary key (id)
    );

    create table iv_briefing (
       id number(19,0) not null,
        excluded_fields varchar2(500 char),
        generated_at timestamp,
        interview_id number(19,0) not null,
        model_name varchar2(100 char),
        persona_id varchar2(20 char),
        status varchar2(20 char) not null,
        summary_json clob,
        primary key (id)
    );

    create table iv_candidate (
       id number(19,0) not null,
        applicant_no varchar2(50 char) not null,
        applicant_kind varchar2(20 char),
        blinded_fields varchar2(500 char),
        created_at timestamp not null,
        job_code varchar2(30 char) not null,
        job_title varchar2(200 char),
        name varchar2(100 char) not null,
        profile_json clob,
        recruitment_id number(19,0) not null,
        source_kind varchar2(20 char),
        track varchar2(20 char) not null,
        updated_at timestamp,
        primary key (id)
    );

    create table iv_eval_criterion (
       id number(19,0) not null,
        code varchar2(50 char) not null,
        description varchar2(1000 char),
        interview_type varchar2(20 char) not null,
        max_score number(10,0) not null,
        name varchar2(100 char) not null,
        order_no number(10,0) not null,
        track varchar2(20 char) not null,
        primary key (id)
    );

    create table iv_evaluation (
       id number(19,0) not null,
        grade varchar2(20 char),
        interview_id number(19,0) not null,
        memo clob,
        scores_json clob,
        is_submitted number(1,0) not null,
        submitted_at timestamp,
        updated_at timestamp,
        user_id number(19,0) not null,
        primary key (id)
    );

    create table iv_ex_attach (
       id number(19,0) not null,
        applicant_id varchar2(50 char) not null,
        extracted_at timestamp,
        extract_method varchar2(10 char),
        reason_code varchar2(20 char),
        reextracted_by varchar2(100 char),
        round_no number(10,0) not null,
        seq_no number(10,0) not null,
        started_at timestamp,
        status varchar2(10 char) not null,
        extracted_text clob,
        primary key (id)
    );

    create table iv_ex_interview (
       id number(19,0) not null,
        applicant_id varchar2(50 char) not null,
        interview_id number(19,0) not null,
        room_name varchar2(200 char),
        source_interview_id varchar2(60 char) not null,
        primary key (id)
    );

    create table iv_ex_qset (
       id number(19,0) not null,
        interview_id number(19,0) not null,
        max_follow_ups number(10,0) not null,
        requested_at timestamp not null,
        requested_by varchar2(100 char),
        round_no number(10,0) not null,
        target_count number(10,0) not null,
        primary key (id)
    );

    create table iv_ex_sync (
       id number(19,0) not null,
        added_count number(10,0) not null,
        applicant_count number(10,0) not null,
        interview_count number(10,0) not null,
        kept_count number(10,0) not null,
        synced_at timestamp not null,
        synced_by varchar2(100 char),
        primary key (id)
    );

    create table iv_ex_table (
       id number(19,0) not null,
        blinded_fields varchar2(500 char),
        table_kind varchar2(40 char) not null,
        row_count number(10,0) not null,
        rows_json clob,
        primary key (id)
    );

    create table iv_follow_up (
       id number(19,0) not null,
        based_on_seq number(10,0),
        client_id varchar2(100 char),
        created_at timestamp not null,
        origin_kind varchar2(20 char),
        question_id number(19,0),
        rationale varchar2(1000 char),
        room_id number(19,0) not null,
        follow_up_text varchar2(1000 char) not null,
        is_used number(1,0) not null,
        primary key (id)
    );

    create table iv_follow_up_setting (
       id number(19,0) not null,
        ban_text clob,
        recommend_count number(10,0) not null,
        interview_kind_id number(19,0) not null,
        prompt_text clob,
        updated_at timestamp,
        updated_by varchar2(100 char),
        is_persona_tone number(1,0) not null,
        primary key (id)
    );

    create table iv_interview (
       id number(19,0) not null,
        candidate_id number(19,0) not null,
        created_at timestamp not null,
        duration_minutes number(10,0),
        interview_mode varchar2(20 char) not null,
        persona_id varchar2(20 char),
        recruitment_id number(19,0) not null,
        scheduled_at timestamp,
        seq_no number(10,0) not null,
        status varchar2(20 char) not null,
        track varchar2(20 char) not null,
        interview_type varchar2(20 char) not null,
        primary key (id)
    );

    create table iv_interview_assignee (
       id number(19,0) not null,
        interview_id number(19,0) not null,
        matched_by varchar2(20 char) not null,
        user_id number(19,0) not null,
        primary key (id)
    );

    create table iv_interview_kind (
       id number(19,0) not null,
        kind_code varchar2(30 char),
        is_enabled number(1,0) not null,
        is_ever_used number(1,0) not null,
        is_live_enabled number(1,0) not null,
        name varchar2(100 char) not null,
        recruit_type_id number(19,0) not null,
        sort_no number(10,0) not null,
        primary key (id)
    );

    create table iv_job_posting (
       id number(19,0) not null,
        jd_text clob,
        job_code varchar2(30 char) not null,
        recruitment_id number(19,0) not null,
        title varchar2(200 char) not null,
        updated_at timestamp,
        primary key (id)
    );

    create table iv_mail_delivery (
       id number(19,0) not null,
        attempts number(10,0) not null,
        body clob,
        created_at timestamp not null,
        employee_no varchar2(50 char) not null,
        error_message varchar2(1000 char),
        interview_id number(19,0) not null,
        next_retry_at timestamp,
        recipient_id varchar2(200 char),
        recipient_name varchar2(200 char),
        sent_at timestamp,
        status varchar2(20 char) not null,
        subject varchar2(500 char),
        updated_at timestamp not null,
        primary key (id)
    );

    create table iv_my_memo (
       id number(19,0) not null,
        interview_id number(19,0) not null,
        memo clob,
        saved_at timestamp not null,
        user_id number(19,0) not null,
        primary key (id)
    );

    create table iv_my_qset (
       id number(19,0) not null,
        created_at timestamp not null,
        interview_id number(19,0) not null,
        note_text varchar2(200 char),
        persona_id varchar2(20 char),
        questions_json clob,
        reasons varchar2(200 char),
        round_no number(10,0) not null,
        user_id number(19,0) not null,
        primary key (id)
    );

    create table iv_ng_file (
       id number(19,0) not null,
        blinded_fields varchar2(500 char),
        edited_at timestamp,
        edited_by varchar2(100 char),
        edit_count number(10,0) not null,
        file_name varchar2(300 char),
        kept_count number(10,0) not null,
        file_kind varchar2(40 char) not null,
        row_count number(10,0) not null,
        rows_json clob,
        uploaded_at timestamp not null,
        uploaded_by varchar2(100 char),
        primary key (id)
    );

    create table iv_ng_group (
       id number(19,0) not null,
        group_code varchar2(50 char) not null,
        interview_date date,
        primary key (id)
    );

    create table iv_ng_qset (
       id number(19,0) not null,
        interview_id number(19,0) not null,
        max_follow_ups number(10,0) not null,
        requested_at timestamp not null,
        requested_by varchar2(100 char),
        round_no number(10,0) not null,
        target_count number(10,0) not null,
        primary key (id)
    );

    create table iv_ng_regen_plan (
       id number(19,0) not null,
        requested_at timestamp not null,
        requested_by varchar2(100 char),
        start_at timestamp not null,
        primary key (id)
    );

    create table iv_qtype_condition (
       id number(19,0) not null,
        condition_text varchar2(1000 char),
        field_keys varchar2(1000 char),
        question_type_id number(19,0) not null,
        source_key varchar2(100 char) not null,
        primary key (id)
    );

    create table iv_question (
       id number(19,0) not null,
        is_asked number(1,0) not null,
        asked_at_seq number(10,0),
        category varchar2(100 char),
        created_at timestamp not null,
        is_fallback number(1,0),
        is_hidden number(1,0) not null,
        intent varchar2(1000 char),
        interview_id number(19,0) not null,
        order_no number(10,0) not null,
        parent_question_id number(19,0),
        source_kind varchar2(20 char) not null,
        question_text varchar2(1000 char) not null,
        primary key (id)
    );

    create table iv_question_bank (
       id number(19,0) not null,
        interview_kind_id number(19,0),
        category varchar2(100 char),
        created_at timestamp not null,
        interview_type varchar2(20 char),
        job_code varchar2(30 char),
        sample_answer clob,
        question_text varchar2(1000 char) not null,
        primary key (id)
    );

    create table iv_question_feedback (
       id number(19,0) not null,
        interview_id number(19,0) not null,
        overall varchar2(20 char),
        updated_at timestamp not null,
        user_id number(19,0) not null,
        votes_json clob,
        primary key (id)
    );

    create table iv_question_setting (
       id number(19,0) not null,
        ban_text clob,
        ban_at timestamp,
        ban_by varchar2(100 char),
        interview_kind_id number(19,0) not null,
        max_follow_ups number(10,0),
        max_questions number(10,0),
        persona_id varchar2(20 char),
        saved_at timestamp,
        saved_by varchar2(100 char),
        primary key (id)
    );

    create table iv_question_type (
       id number(19,0) not null,
        ban_text clob,
        condition_join varchar2(10 char) not null,
        criteria clob,
        description varchar2(1000 char),
        is_enabled number(1,0) not null,
        examples clob,
        fallback_text clob,
        interview_kind_id number(19,0) not null,
        name varchar2(100 char) not null,
        priority_no number(10,0) not null,
        updated_at timestamp,
        updated_by varchar2(100 char),
        primary key (id)
    );

    create table iv_recruit_type (
       id number(19,0) not null,
        type_code varchar2(30 char) not null,
        is_enabled number(1,0) not null,
        name varchar2(100 char) not null,
        sort_no number(10,0) not null,
        track varchar2(20 char) not null,
        primary key (id)
    );

    create table iv_recruitment (
       id number(19,0) not null,
        created_at timestamp not null,
        end_dt date,
        start_dt date,
        title varchar2(200 char) not null,
        track varchar2(20 char) not null,
        primary key (id)
    );

    create table iv_report (
       id number(19,0) not null,
        basis varchar2(20 char) not null,
        content_json clob,
        detail_level varchar2(20 char) not null,
        generated_at timestamp not null,
        interview_id number(19,0) not null,
        model_name varchar2(100 char),
        version_no number(10,0) not null,
        primary key (id)
    );

    create table iv_report_item (
       id number(19,0) not null,
        description varchar2(1000 char),
        name varchar2(100 char) not null,
        report_setting_id number(19,0) not null,
        sort_no number(10,0) not null,
        primary key (id)
    );

    create table iv_report_setting (
       id number(19,0) not null,
        include_bad number(1,0) not null,
        include_good number(1,0) not null,
        include_quote number(1,0) not null,
        include_unknown number(1,0) not null,
        interview_kind_id number(19,0) not null,
        prompt_text clob,
        updated_at timestamp,
        updated_by varchar2(100 char),
        primary key (id)
    );

    create table iv_room (
       id number(19,0) not null,
        created_at timestamp not null,
        ended_at timestamp,
        ended_by_user_id number(19,0),
        interview_id number(19,0) not null,
        post_stt_model varchar2(100 char),
        started_at timestamp,
        status varchar2(20 char) not null,
        primary key (id)
    );

    create table iv_room_event (
       id number(19,0) not null,
        created_at timestamp not null,
        data_json clob,
        message varchar2(1000 char),
        room_id number(19,0) not null,
        event_type varchar2(50 char) not null,
        primary key (id)
    );

    create table iv_upload_batch (
       id number(19,0) not null,
        failed_rows number(10,0) not null,
        file_name varchar2(300 char),
        recruitment_id number(19,0) not null,
        success_rows number(10,0) not null,
        total_rows number(10,0) not null,
        uploaded_at timestamp not null,
        uploaded_by_id number(19,0),
        uploaded_by_name varchar2(100 char),
        primary key (id)
    );

    create table iv_upload_error (
       id number(19,0) not null,
        batch_id number(19,0) not null,
        cell_value varchar2(500 char),
        error_code varchar2(50 char),
        column_name varchar2(100 char),
        error_message varchar2(500 char),
        row_no number(10,0) not null,
        primary key (id)
    );

    create table iv_user_account (
       id number(19,0) not null,
        is_active number(1,0) not null,
        department varchar2(100 char),
        employee_no varchar2(30 char) not null,
        grant_experienced_last date,
        grant_expires_on date,
        grant_new_grad_last date,
        job_codes varchar2(500 char),
        name varchar2(100 char) not null,
        role_code varchar2(20 char) not null,
        role_at timestamp,
        role_by varchar2(100 char),
        primary key (id)
    );

    create table iv_utterance (
       id number(19,0) not null,
        end_ms number(19,0),
        matched_question_id number(19,0),
        raw_text clob,
        refined_text clob,
        room_id number(19,0) not null,
        saved_at timestamp,
        seq_no number(10,0) not null,
        source_kind varchar2(20 char) not null,
        speaker varchar2(20 char) not null,
        speaker_method varchar2(20 char) not null,
        start_ms number(19,0),
        primary key (id)
    );

    create table persona (
       persona_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        description varchar2(1000 char) not null,
        is_enabled varchar2(1 char) not null,
        follow_up_guide varchar2(1000 char),
        guard_rule varchar2(1000 char),
        interview_style varchar2(1000 char) not null,
        persona_name varchar2(100 char) not null,
        question_length varchar2(10 char) not null,
        badge_tone varchar2(30 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        primary key (persona_id)
    );

    alter table common_code 
       add constraint common_code_code_name_unique unique (group_code, code_name);

    alter table common_code_group 
       add constraint common_code_group_group_name_unique unique (group_name);

    alter table iv_ai_evaluation 
       add constraint UK_IV_AI_EVAL_INTERVIEW unique (interview_id);
create index IX_IV_AI_JOB_INTERVIEW on iv_ai_job (interview_id);
create index IX_IV_AI_JOB_STATUS on iv_ai_job (status);

    alter table iv_briefing 
       add constraint UK_IV_BRIEFING_INTERVIEW unique (interview_id);

    alter table iv_candidate 
       add constraint UK_IV_CANDIDATE_APPL_NO unique (recruitment_id, applicant_no);

    alter table iv_eval_criterion 
       add constraint UK_IV_EVAL_CRITERION unique (track, interview_type, code);

    alter table iv_evaluation 
       add constraint UK_IV_EVALUATION unique (interview_id, user_id);

    alter table iv_ex_attach 
       add constraint UK_IV_EX_ATTACH unique (applicant_id, seq_no);

    alter table iv_ex_interview 
       add constraint UK_IV_EX_INTERVIEW_SRC unique (source_interview_id);

    alter table iv_ex_interview 
       add constraint UK_IV_EX_INTERVIEW_IV unique (interview_id);

    alter table iv_ex_qset 
       add constraint UK_IV_EX_QSET_INTERVIEW unique (interview_id);

    alter table iv_ex_table 
       add constraint UK_IV_EX_TABLE_KIND unique (table_kind);
create index IX_IV_FOLLOW_UP_ROOM on iv_follow_up (room_id);

    alter table iv_follow_up_setting 
       add constraint UK_IV_FUSETTING_KIND unique (interview_kind_id);
create index IX_IV_INTERVIEW_CAND on iv_interview (candidate_id);
create index IX_IV_INTERVIEW_RECR on iv_interview (recruitment_id);
create index IX_IV_INTERVIEW_SCHED on iv_interview (scheduled_at);
create index IX_IV_ASSIGNEE_USER on iv_interview_assignee (user_id);

    alter table iv_interview_assignee 
       add constraint UK_IV_ASSIGNEE unique (interview_id, user_id);

    alter table iv_interview_kind 
       add constraint UK_IV_IKIND_CODE unique (recruit_type_id, kind_code);

    alter table iv_interview_kind 
       add constraint UK_IV_IKIND_NAME unique (recruit_type_id, name);

    alter table iv_job_posting 
       add constraint UK_IV_JOB_POSTING_CODE unique (recruitment_id, job_code);
create index IX_IV_MAIL_DELIVERY_ST on iv_mail_delivery (status);

    alter table iv_mail_delivery 
       add constraint UK_IV_MAIL_DELIVERY unique (interview_id, employee_no);

    alter table iv_my_memo 
       add constraint UK_IV_MY_MEMO unique (interview_id, user_id);

    alter table iv_my_qset 
       add constraint UK_IV_MY_QSET unique (interview_id, user_id);

    alter table iv_ng_file 
       add constraint UK_IV_NG_FILE_KIND unique (file_kind);

    alter table iv_ng_group 
       add constraint UK_IV_NG_GROUP_CODE unique (group_code);

    alter table iv_ng_qset 
       add constraint UK_IV_NG_QSET_INTERVIEW unique (interview_id);
create index IX_IV_QTCOND_QTYPE on iv_qtype_condition (question_type_id);
create index IX_IV_QUESTION_INTERVIEW on iv_question (interview_id);
create index IX_IV_QBANK_JOB on iv_question_bank (job_code);
create index IX_IV_QBANK_KIND on iv_question_bank (interview_kind_id);

    alter table iv_question_feedback 
       add constraint UK_IV_Q_FEEDBACK_IV_USER unique (interview_id, user_id);

    alter table iv_question_setting 
       add constraint UK_IV_QSETTING_KIND unique (interview_kind_id);
create index IX_IV_QTYPE_KIND on iv_question_type (interview_kind_id);

    alter table iv_recruit_type 
       add constraint UK_IV_RECRUIT_TYPE unique (track, type_code);

    alter table iv_report 
       add constraint UK_IV_REPORT_VERSION unique (interview_id, version_no);
create index IX_IV_REPORT_ITEM_SET on iv_report_item (report_setting_id);

    alter table iv_report_setting 
       add constraint UK_IV_RSETTING_KIND unique (interview_kind_id);

    alter table iv_room 
       add constraint UK_IV_ROOM_INTERVIEW unique (interview_id);
create index IX_IV_ROOM_EVENT_ROOM on iv_room_event (room_id);
create index IX_IV_UPLOAD_BATCH_RECR on iv_upload_batch (recruitment_id);
create index IX_IV_UPLOAD_ERROR_BATCH on iv_upload_error (batch_id);

    alter table iv_user_account 
       add constraint UK_IV_USER_EMP_NO unique (employee_no);

    alter table iv_utterance 
       add constraint UK_IV_UTTERANCE_SEQ unique (room_id, seq_no);
