-- 면접 지원 백엔드 Oracle 스키마.
-- 이 파일은 자동 생성된다. 직접 고치지 말고 엔티티를 고친 뒤 ./gradlew generateOracleSchema 를 실행한다.
-- 운영 DB 에 이미 테이블이 있으면 이 파일을 통째로 실행하지 말고, 바뀐 부분만 ALTER 문으로 옮긴다(docs/database.md).

create sequence common_sequence start with 1 increment by  1;
create sequence experienced_sequence start with 1 increment by  1;
create sequence iv_ai_evaluation_seq start with 1 increment by  1;
create sequence iv_ai_job_seq start with 1 increment by  1;
create sequence iv_briefing_seq start with 1 increment by  1;
create sequence iv_candidate_seq start with 1 increment by  1;
create sequence iv_eval_criterion_seq start with 1 increment by  1;
create sequence iv_evaluation_seq start with 1 increment by  1;
create sequence iv_ex_interview_seq start with 1 increment by  1;
create sequence iv_ex_qset_seq start with 1 increment by  1;
create sequence iv_ex_table_seq start with 1 increment by  1;
create sequence iv_follow_up_seq start with 1 increment by  1;
create sequence iv_interview_assignee_seq start with 1 increment by  1;
create sequence iv_interview_seq start with 1 increment by  1;
create sequence iv_job_posting_seq start with 1 increment by  1;
create sequence iv_mail_delivery_seq start with 1 increment by  1;
create sequence iv_my_memo_seq start with 1 increment by  1;
create sequence iv_my_qset_seq start with 1 increment by  1;
create sequence iv_ng_file_seq start with 1 increment by  1;
create sequence iv_ng_group_seq start with 1 increment by  1;
create sequence iv_ng_qset_seq start with 1 increment by  1;
create sequence iv_question_bank_seq start with 1 increment by  1;
create sequence iv_question_feedback_seq start with 1 increment by  1;
create sequence iv_question_seq start with 1 increment by  1;
create sequence iv_recruitment_seq start with 1 increment by  1;
create sequence iv_report_seq start with 1 increment by  1;
create sequence iv_room_event_seq start with 1 increment by  1;
create sequence iv_room_seq start with 1 increment by  1;
create sequence iv_upload_batch_seq start with 1 increment by  1;
create sequence iv_upload_error_seq start with 1 increment by  1;
create sequence iv_user_account_seq start with 1 increment by  1;
create sequence iv_utterance_seq start with 1 increment by  1;
create sequence new_grad_sequence start with 1 increment by  1;
create sequence question_sequence start with 1 increment by  1;

    create table agent (
       agent_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        applicant_type varchar2(30 char) not null,
        interview_kind_code varchar2(30 char) not null,
        is_enabled varchar2(1 char) not null,
        has_been_enabled varchar2(1 char) not null,
        is_ai_enabled varchar2(1 char) not null,
        interview_kind_name varchar2(100 char) not null,
        sort_order number(10,0) not null,
        track varchar2(20 char) not null,
        primary key (agent_id)
    );

    create table common_code (
       code varchar2(30 char) not null,
        group_code varchar2(30 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        description varchar2(1000 char),
        is_enabled varchar2(1 char) not null,
        extra_value_1 varchar2(1000 char),
        extra_value_2 varchar2(1000 char),
        extra_value_3 varchar2(1000 char),
        code_name varchar2(100 char) not null,
        sort_order number(10,0) not null,
        badge_tone varchar2(20 char),
        primary key (code, group_code)
    );

    create table common_code_group (
       group_code varchar2(30 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        description varchar2(1000 char),
        group_name varchar2(100 char) not null,
        sort_order number(10,0) not null,
        primary key (group_code)
    );

    create table experienced_applicant (
       applicant_number varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        applicant_type varchar2(30 char),
        apply_department_code varchar2(20 char),
        apply_department_name varchar2(100 char),
        data_base_at timestamp,
        import_id varchar2(20 char) not null,
        name varchar2(50 char) not null,
        recruiter_code varchar2(30 char),
        sourcing_channel varchar2(50 char),
        primary key (applicant_number)
    );

    create table experienced_applicant_activity (
       applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        activity_detail clob,
        activity_name varchar2(200 char),
        activity_type varchar2(30 char),
        end_at timestamp,
        start_at timestamp,
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_attachment (
       attachment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        applicant_number varchar2(20 char) not null,
        extracted_character_count number(10,0),
        document_type varchar2(30 char),
        extracted_at timestamp,
        failure_reason varchar2(1000 char),
        file_fingerprint varchar2(64 char),
        file_kind varchar2(20 char) not null,
        file_name varchar2(255 char) not null,
        file_size number(19,0),
        last_attempted_at timestamp,
        extraction_method varchar2(10 char),
        extraction_round number(10,0) not null,
        sequence_number number(10,0) not null,
        source_file_key varchar2(200 char) not null,
        extraction_status varchar2(20 char) not null,
        storage_path varchar2(500 char),
        extracted_text clob,
        primary key (attachment_id)
    );

    create table experienced_applicant_education (
       applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        admission_at timestamp,
        advisor varchar2(50 char),
        education_level varchar2(30 char),
        is_final_education varchar2(1 char),
        graduation_at timestamp,
        graduation_status varchar2(20 char),
        is_integrated_phd varchar2(1 char),
        lab_name varchar2(100 char),
        major_field varchar2(50 char),
        major_name varchar2(100 char),
        school_location varchar2(100 char),
        school_name varchar2(100 char),
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_import (
       import_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        existing_applicant_count number(10,0),
        failure_reason varchar2(1000 char),
        finished_at timestamp,
        new_applicant_count number(10,0),
        new_attachment_count number(10,0),
        received_applicant_count number(10,0),
        received_schedule_count number(10,0),
        schedule_alert_count number(10,0),
        import_status varchar2(20 char) not null,
        untyped_applicant_count number(10,0),
        primary key (import_id)
    );

    create table experienced_applicant_import_result (
       applicant_number varchar2(20 char) not null,
        import_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        applicant_name varchar2(50 char),
        applicant_type varchar2(30 char),
        result_code varchar2(20 char) not null,
        primary key (applicant_number, import_id)
    );

    create table experienced_applicant_language_certificate (
       applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        category varchar2(20 char),
        certificate_name varchar2(100 char),
        grade_score varchar2(30 char),
        language varchar2(30 char),
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_motivation (
       applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        content clob,
        item_name varchar2(200 char),
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_research_career (
       applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        end_at timestamp,
        research_detail clob,
        research_organization varchar2(100 char),
        research_title varchar2(300 char),
        start_at timestamp,
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_work_career (
       applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        company_name varchar2(100 char),
        is_employed varchar2(1 char),
        job_duty varchar2(100 char),
        job_title varchar2(50 char),
        join_at timestamp,
        leave_at timestamp,
        is_main_career varchar2(1 char),
        responsibilities clob,
        work_country varchar2(50 char),
        primary key (applicant_number, sequence_number)
    );

    create table experienced_follow_up_adoption (
       employee_number varchar2(30 char) not null,
        recommendation_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        adoption_method varchar2(20 char) not null,
        primary key (employee_number, recommendation_id)
    );

    create table experienced_follow_up_recommendation (
       recommendation_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        agent_recommendation_key varchar2(50 char),
        interview_session_id varchar2(20 char) not null,
        origin_kind varchar2(20 char) not null,
        prepared_question_id varchar2(20 char),
        question_id varchar2(20 char),
        rationale varchar2(500 char),
        recommendation_text varchar2(1000 char) not null,
        utterance_id varchar2(20 char),
        primary key (recommendation_id)
    );

    create table experienced_interview_evaluation (
       employee_number varchar2(30 char) not null,
        interview_id varchar2(20 char) not null,
        report_item_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        evaluation_text varchar2(1000 char) not null,
        report_item_name varchar2(100 char) not null,
        report_item_sort_order number(10,0) not null,
        primary key (employee_number, interview_id, report_item_id)
    );

    create table experienced_interview_report (
       interview_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        ai_model_name varchar2(100 char),
        attempt_count number(10,0) not null,
        content clob,
        failure_reason varchar2(1000 char),
        generated_at timestamp,
        last_attempted_at timestamp,
        next_attempt_at timestamp,
        referenced_question_count number(10,0),
        report_status varchar2(20 char) not null,
        skip_reason varchar2(30 char),
        primary key (interview_id)
    );

    create table experienced_interview_schedule (
       interview_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        agent_id varchar2(20 char),
        applicant_number varchar2(20 char) not null,
        end_at timestamp,
        interview_kind_code varchar2(30 char) not null,
        match_status varchar2(20 char) not null,
        place_name varchar2(100 char),
        schedule_number varchar2(30 char) not null,
        start_at timestamp not null,
        primary key (interview_id)
    );

    create table experienced_interview_schedule_interviewer (
       employee_number varchar2(30 char) not null,
        interview_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        knox_id varchar2(50 char),
        primary key (employee_number, interview_id)
    );

    create table experienced_interview_session (
       interview_session_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        ended_at timestamp,
        ended_by varchar2(30 char),
        interview_id varchar2(20 char) not null,
        main_interviewer_employee_number varchar2(30 char),
        session_status varchar2(20 char) not null,
        speech_recognition_model_name varchar2(100 char),
        started_at timestamp,
        started_by varchar2(30 char),
        primary key (interview_session_id)
    );

    create table experienced_interview_utterance (
       utterance_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        end_offset_milliseconds number(19,0),
        interview_session_id varchar2(20 char) not null,
        question_id varchar2(20 char),
        raw_text varchar2(1000 char),
        refined_text varchar2(1000 char),
        sequence_number number(10,0) not null,
        speaker varchar2(20 char) not null,
        speaker_method varchar2(20 char),
        start_offset_milliseconds number(19,0),
        transcript_source varchar2(10 char) not null,
        primary key (utterance_id)
    );

    create table experienced_interviewer_memo (
       employee_number varchar2(30 char) not null,
        interview_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        memo_text clob,
        primary key (employee_number, interview_id)
    );

    create table experienced_mail_delivery (
       employee_number varchar2(30 char) not null,
        interview_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        attempt_count number(10,0) not null,
        delivery_status varchar2(20 char) not null,
        failure_reason varchar2(1000 char),
        last_attempted_at timestamp,
        next_attempt_at timestamp,
        recipient_email varchar2(200 char),
        sent_at timestamp,
        primary key (employee_number, interview_id)
    );

    create table experienced_pre_interview_report (
       pre_interview_report_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        ai_model_name varchar2(100 char),
        applicant_number varchar2(20 char) not null,
        attempt_count number(10,0) not null,
        content clob,
        creation_cause varchar2(30 char) not null,
        is_current varchar2(1 char) not null,
        failure_reason varchar2(1000 char),
        generated_at timestamp,
        generation_status varchar2(20 char) not null,
        last_attempted_at timestamp not null,
        next_attempt_at timestamp,
        primary key (pre_interview_report_id)
    );

    create table experienced_pre_interview_report_attachment (
       attachment_id varchar2(20 char) not null,
        pre_interview_report_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        file_name varchar2(255 char) not null,
        usage_status varchar2(20 char) not null,
        used_extraction_round number(10,0),
        primary key (attachment_id, pre_interview_report_id)
    );

    create table experienced_question (
       question_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        copied_from_question_id varchar2(20 char),
        is_fallback varchar2(1 char) not null,
        parent_question_id varchar2(20 char),
        question_set_id varchar2(20 char) not null,
        question_text varchar2(1000 char) not null,
        question_type_id varchar2(20 char),
        question_type_name varchar2(100 char),
        question_type_priority number(10,0),
        referenced_information varchar2(500 char),
        sequence_number number(10,0) not null,
        primary key (question_id)
    );

    create table experienced_question_asked_mark (
       asked_mark_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        asked_at_sequence_number number(10,0),
        employee_number varchar2(30 char) not null,
        question_id varchar2(20 char),
        recommendation_id varchar2(20 char),
        primary key (asked_mark_id)
    );

    create table experienced_question_set (
       question_set_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        agent_id varchar2(20 char) not null,
        ai_model_name varchar2(100 char),
        applicant_number varchar2(20 char) not null,
        attempt_count number(10,0) not null,
        base_question_set_id varchar2(20 char),
        creation_cause varchar2(30 char) not null,
        creator_kind varchar2(20 char) not null,
        is_current varchar2(1 char) not null,
        failure_reason varchar2(1000 char),
        generated_at timestamp,
        generation_result varchar2(20 char) not null,
        interviewer_employee_number varchar2(30 char),
        last_attempted_at timestamp not null,
        next_attempt_at timestamp,
        persona_id varchar2(20 char),
        pre_interview_report_id varchar2(20 char),
        regeneration_scope varchar2(20 char) not null,
        target_question_count number(10,0) not null,
        primary key (question_set_id)
    );

    create table experienced_question_type_judgment (
       priority_order number(10,0) not null,
        question_set_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        judgment_reason varchar2(1000 char),
        judgment_result varchar2(20 char) not null,
        is_question_made varchar2(1 char) not null,
        question_type_id varchar2(20 char) not null,
        question_type_name varchar2(100 char) not null,
        target_kind varchar2(10 char) not null,
        target_rule varchar2(1000 char),
        primary key (priority_order, question_set_id)
    );

    create table follow_up_setting (
       agent_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        banned_question varchar2(1000 char),
        recommendation_count number(10,0) not null,
        generation_guide clob not null,
        use_persona_tone varchar2(1 char) not null,
        primary key (agent_id)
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
        interview_kind_id varchar2(20 char),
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

    create table new_grad_applicant (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        applicant_type varchar2(30 char) not null,
        apply_division varchar2(50 char),
        company_name varchar2(100 char),
        job_category varchar2(50 char),
        job_group varchar2(50 char),
        name varchar2(50 char) not null,
        recruitment_category varchar2(50 char),
        recruitment_round varchar2(20 char),
        recruitment_year number(10,0),
        primary key (applicant_number, recruitment_id)
    );

    create table new_grad_applicant_activity (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        activity_detail clob,
        activity_name varchar2(200 char),
        activity_type varchar2(30 char),
        category varchar2(20 char),
        category_code varchar2(20 char),
        end_year_month varchar2(6 char),
        start_year_month varchar2(6 char),
        primary key (applicant_number, recruitment_id, sequence_number)
    );

    create table new_grad_applicant_award (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        award_detail clob,
        award_name varchar2(200 char),
        award_organization varchar2(100 char),
        award_type varchar2(20 char),
        award_year_month varchar2(6 char),
        season_id varchar2(50 char),
        primary key (applicant_number, recruitment_id, sequence_number)
    );

    create table new_grad_applicant_basic (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        academic_note clob,
        admission_year_month varchar2(6 char),
        advisor varchar2(50 char),
        apply_division_1 varchar2(50 char),
        apply_education varchar2(50 char),
        college_name varchar2(100 char),
        desired_job_1 varchar2(50 char),
        desired_job_2 varchar2(50 char),
        desired_job_3 varchar2(50 char),
        desired_region_1 varchar2(50 char),
        desired_region_2 varchar2(50 char),
        desired_region_3 varchar2(50 char),
        final_education varchar2(50 char),
        grade_point_converted number(5,2),
        grade_point_earned number(3,2),
        grade_point_maximum number(3,2),
        graduate_detail_major varchar2(100 char),
        graduate_thesis_title varchar2(300 char),
        graduation_status varchar2(20 char),
        graduation_year_month varchar2(6 char),
        hobby_and_skill varchar2(200 char),
        job_group_1 varchar2(50 char),
        job_posting_number varchar2(50 char),
        liberal_credit number(5,1),
        liberal_grade_point_average number(5,2),
        liberal_grade_point_converted number(5,2),
        liberal_grade_point_maximum number(5,2),
        main_activities clob,
        major_credit number(5,1),
        major_field varchar2(50 char),
        major_grade_point_average number(5,2),
        major_grade_point_converted number(5,2),
        major_grade_point_maximum number(5,2),
        major_name varchar2(100 char),
        military_branch varchar2(20 char),
        military_discharge_rank varchar2(20 char),
        military_discharge_type varchar2(20 char),
        military_discharged_at timestamp,
        military_enlisted_at timestamp,
        military_exemption_reason varchar2(200 char),
        military_exemption_type varchar2(20 char),
        military_service_status varchar2(20 char),
        pass_status varchar2(50 char),
        progress_stage varchar2(50 char),
        required_language varchar2(100 char),
        required_language_certificate_number varchar2(50 char),
        required_language_grade varchar2(30 char),
        required_language_test_at timestamp,
        required_language_test_location varchar2(100 char),
        respected_person varchar2(100 char),
        respected_reason clob,
        school_name varchar2(100 char),
        school_region varchar2(50 char),
        test_type varchar2(50 char),
        total_credit number(5,1),
        total_grade_point_average number(5,2),
        total_grade_point_converted number(5,2),
        total_grade_point_maximum number(5,2),
        primary key (applicant_number, recruitment_id)
    );

    create table new_grad_applicant_career (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        career_detail clob,
        company_name varchar2(100 char),
        department varchar2(100 char),
        is_employed varchar2(1 char),
        is_intern varchar2(1 char),
        job_duty varchar2(100 char),
        join_year_month varchar2(6 char),
        leave_year_month varchar2(6 char),
        location varchar2(100 char),
        position varchar2(50 char),
        primary key (applicant_number, recruitment_id, sequence_number)
    );

    create table new_grad_applicant_certificate (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        acquired_at timestamp,
        category varchar2(20 char),
        certificate_grade varchar2(30 char),
        certificate_name varchar2(100 char),
        certificate_number varchar2(50 char),
        maximum_score number(6,1),
        score number(6,1),
        test_location varchar2(100 char),
        primary key (applicant_number, recruitment_id, sequence_number)
    );

    create table new_grad_applicant_course (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        course_name varchar2(100 char),
        course_type varchar2(20 char),
        course_year number(10,0),
        credit number(3,1),
        grade varchar2(5 char),
        grade_year number(10,0),
        major_field varchar2(50 char),
        major_name varchar2(100 char),
        remark varchar2(200 char),
        school_name varchar2(100 char),
        semester varchar2(10 char),
        primary key (applicant_number, recruitment_id, sequence_number)
    );

    create table new_grad_applicant_education (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        academic_note clob,
        admission_year_month varchar2(6 char),
        advisor varchar2(50 char),
        college_name varchar2(100 char),
        education_level varchar2(30 char),
        grade_point_converted number(5,2),
        grade_point_earned number(3,2),
        grade_point_maximum number(3,2),
        graduate_detail_major varchar2(100 char),
        graduate_thesis_title varchar2(300 char),
        graduation_status varchar2(20 char),
        graduation_year_month varchar2(6 char),
        is_apply_education varchar2(1 char),
        major_field varchar2(50 char),
        major_name varchar2(100 char),
        school_code varchar2(20 char),
        school_name varchar2(100 char),
        school_region varchar2(50 char),
        school_region_code varchar2(20 char),
        primary key (applicant_number, recruitment_id, sequence_number)
    );

    create table new_grad_applicant_essay (
       applicant_number varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        essay_1 clob,
        essay_2 clob,
        essay_3 clob,
        essay_4 clob,
        essay_topic_1 varchar2(500 char),
        essay_topic_2 varchar2(500 char),
        essay_topic_3 varchar2(500 char),
        essay_topic_4 varchar2(500 char),
        rw varchar2(50 char),
        primary key (applicant_number, recruitment_id)
    );

    create table new_grad_applicant_schedule (
       applicant_number varchar2(20 char) not null,
        interview_kind_code varchar2(30 char) not null,
        recruitment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        file_applicant_name varchar2(50 char),
        group_code varchar2(30 char) not null,
        interview_order number(10,0) not null,
        time_slot varchar2(10 char),
        primary key (applicant_number, interview_kind_code, recruitment_id)
    );

    create table new_grad_interviewer_group (
       group_code varchar2(30 char) not null,
        interview_kind_code varchar2(30 char) not null,
        recruitment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        interview_at timestamp,
        primary key (group_code, interview_kind_code, recruitment_id)
    );

    create table new_grad_interviewer_schedule (
       employee_number varchar2(30 char) not null,
        group_code varchar2(30 char) not null,
        interview_kind_code varchar2(30 char) not null,
        recruitment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        knox_id varchar2(50 char),
        primary key (employee_number, group_code, interview_kind_code, recruitment_id)
    );

    create table new_grad_pre_interview_report (
       pre_interview_report_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        ai_model_name varchar2(100 char),
        applicant_number varchar2(20 char) not null,
        attempt_count number(10,0) not null,
        content clob,
        creation_cause varchar2(30 char) not null,
        is_current varchar2(1 char) not null,
        failure_reason varchar2(1000 char),
        generated_at timestamp,
        generation_status varchar2(20 char) not null,
        last_attempted_at timestamp not null,
        needs_regeneration varchar2(1 char) not null,
        needs_regeneration_cause varchar2(30 char),
        next_attempt_at timestamp,
        recruitment_id varchar2(20 char) not null,
        primary key (pre_interview_report_id)
    );

    create table new_grad_question (
       question_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        copied_from_question_id varchar2(20 char),
        is_fallback varchar2(1 char) not null,
        parent_question_id varchar2(20 char),
        question_set_id varchar2(20 char) not null,
        question_text varchar2(1000 char) not null,
        question_type_id varchar2(20 char),
        question_type_name varchar2(100 char),
        question_type_priority number(10,0),
        referenced_information varchar2(500 char),
        sequence_number number(10,0) not null,
        primary key (question_id)
    );

    create table new_grad_question_asked_mark (
       employee_number varchar2(30 char) not null,
        question_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        primary key (employee_number, question_id)
    );

    create table new_grad_question_set (
       question_set_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        agent_id varchar2(20 char) not null,
        ai_model_name varchar2(100 char),
        applicant_number varchar2(20 char) not null,
        attempt_count number(10,0) not null,
        base_question_set_id varchar2(20 char),
        creation_cause varchar2(30 char) not null,
        creator_kind varchar2(20 char) not null,
        is_current varchar2(1 char) not null,
        failure_reason varchar2(1000 char),
        generated_at timestamp,
        generation_result varchar2(20 char) not null,
        interviewer_employee_number varchar2(30 char),
        last_attempted_at timestamp not null,
        needs_regeneration varchar2(1 char) not null,
        needs_regeneration_cause varchar2(30 char),
        next_attempt_at timestamp,
        persona_id varchar2(20 char),
        pre_interview_report_id varchar2(20 char),
        recruitment_id varchar2(20 char) not null,
        regeneration_scope varchar2(20 char) not null,
        target_question_count number(10,0) not null,
        primary key (question_set_id)
    );

    create table new_grad_question_type_judgment (
       priority_order number(10,0) not null,
        question_set_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        judgment_reason varchar2(1000 char),
        judgment_result varchar2(20 char) not null,
        is_question_made varchar2(1 char) not null,
        question_type_id varchar2(20 char) not null,
        question_type_name varchar2(100 char) not null,
        target_kind varchar2(10 char) not null,
        target_rule varchar2(1000 char),
        primary key (priority_order, question_set_id)
    );

    create table new_grad_recruitment (
       recruitment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        closed_at timestamp,
        recruitment_half varchar2(2 char) not null,
        recruitment_name varchar2(60 char) not null,
        regeneration_requested_at timestamp,
        regeneration_requested_by varchar2(30 char),
        regeneration_scheduled_at timestamp,
        status varchar2(20 char) not null,
        recruitment_year number(10,0) not null,
        primary key (recruitment_id)
    );

    create table permission (
       permission_code varchar2(30 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        description varchar2(1000 char),
        is_enabled varchar2(1 char) not null,
        permission_name varchar2(100 char) not null,
        sort_order number(10,0) not null,
        primary key (permission_code)
    );

    create table permission_assignment (
       permission_assignment_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        department_code varchar2(30 char),
        employee_number varchar2(30 char),
        end_at timestamp,
        grant_source varchar2(30 char) not null,
        permission_code varchar2(30 char) not null,
        start_at timestamp not null,
        primary key (permission_assignment_id)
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

    create table question_bank (
       question_bank_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        agent_id varchar2(20 char) not null,
        category varchar2(50 char),
        job_field varchar2(30 char) not null,
        question_text varchar2(1000 char) not null,
        primary key (question_bank_id)
    );

    create table question_generation_setting (
       agent_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        banned_question varchar2(1000 char),
        banned_question_updated_at timestamp not null,
        banned_question_updated_by varchar2(30 char) not null,
        expected_follow_up_count number(10,0) not null,
        max_question_count number(10,0) not null,
        question_setting_updated_at timestamp not null,
        question_setting_updated_by varchar2(30 char) not null,
        primary key (agent_id)
    );

    create table question_type (
       question_type_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        agent_id varchar2(20 char) not null,
        banned_question varchar2(1000 char),
        generation_criteria clob not null,
        description varchar2(500 char) not null,
        is_enabled varchar2(1 char) not null,
        question_examples varchar2(1000 char),
        fallback_question varchar2(500 char),
        question_type_name varchar2(100 char) not null,
        priority_order number(10,0) not null,
        target_rule varchar2(1000 char),
        target_kind varchar2(10 char) not null,
        tested_target_rule varchar2(1000 char),
        unsure_action varchar2(10 char) not null,
        primary key (question_type_id)
    );

    create table report_item (
       report_item_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        agent_id varchar2(20 char) not null,
        description varchar2(500 char),
        item_name varchar2(100 char) not null,
        sort_order number(10,0) not null,
        primary key (report_item_id)
    );

    create table report_setting (
       agent_id varchar2(20 char) not null,
        created_at timestamp not null,
        created_by varchar2(30 char) not null,
        is_deleted varchar2(1 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(30 char) not null,
        include_weak varchar2(1 char) not null,
        include_good varchar2(1 char) not null,
        include_quote varchar2(1 char) not null,
        include_unknown varchar2(1 char) not null,
        writing_guide clob not null,
        primary key (agent_id)
    );
create index agent_applicant_type_sort_order_index on agent (applicant_type, sort_order);

    alter table common_code 
       add constraint common_code_code_name_unique unique (group_code, code_name);

    alter table common_code_group 
       add constraint common_code_group_group_name_unique unique (group_name);
create index exp_applicant_applicant_type_index on experienced_applicant (applicant_type);
create index exp_applicant_import_id_index on experienced_applicant (import_id);
create index exp_applicant_attachment_applicant_number_index on experienced_applicant_attachment (applicant_number, sequence_number);
create index exp_applicant_import_created_at_index on experienced_applicant_import (created_at);
create index exp_applicant_import_result_applicant_number_index on experienced_applicant_import_result (applicant_number);
create index exp_follow_up_recommendation_agent_key_index on experienced_follow_up_recommendation (interview_session_id, agent_recommendation_key);
create index exp_follow_up_recommendation_utterance_id_index on experienced_follow_up_recommendation (utterance_id);
create index exp_follow_up_recommendation_question_id_index on experienced_follow_up_recommendation (question_id);
create index exp_follow_up_recommendation_prepared_question_id_index on experienced_follow_up_recommendation (prepared_question_id);
create index exp_interview_evaluation_report_item_id_index on experienced_interview_evaluation (report_item_id);
create index exp_interview_report_status_index on experienced_interview_report (report_status, next_attempt_at);
create index exp_interview_schedule_applicant_number_index on experienced_interview_schedule (applicant_number);
create index exp_interview_schedule_start_at_index on experienced_interview_schedule (start_at);
create index exp_interview_schedule_agent_id_index on experienced_interview_schedule (agent_id);

    alter table experienced_interview_schedule 
       add constraint exp_interview_schedule_source_unique unique (schedule_number);
create index exp_interview_schedule_interviewer_employee_number_index on experienced_interview_schedule_interviewer (employee_number);
create index exp_interview_session_schedule_index on experienced_interview_session (interview_id);
create index exp_interview_utterance_question_id_index on experienced_interview_utterance (question_id);

    alter table experienced_interview_utterance 
       add constraint exp_interview_utterance_order_unique unique (interview_session_id, transcript_source, sequence_number);
create index exp_mail_delivery_status_index on experienced_mail_delivery (delivery_status, next_attempt_at);
create index exp_pre_interview_report_applicant_number_index on experienced_pre_interview_report (applicant_number);
create index exp_pre_interview_report_generation_status_next_attempt_at_index on experienced_pre_interview_report (generation_status, next_attempt_at);
create index exp_pre_interview_report_attachment_attachment_id_index on experienced_pre_interview_report_attachment (attachment_id);
create index exp_question_set_index on experienced_question (question_set_id, parent_question_id, sequence_number);
create index exp_question_parent_question_id_index on experienced_question (parent_question_id);
create index exp_question_copied_from_question_id_index on experienced_question (copied_from_question_id);
create index exp_question_question_type_id_index on experienced_question (question_type_id);
create index exp_question_asked_mark_question_index on experienced_question_asked_mark (employee_number, question_id);
create index exp_question_asked_mark_recommendation_index on experienced_question_asked_mark (employee_number, recommendation_id);
create index exp_question_asked_mark_question_id_index on experienced_question_asked_mark (question_id);
create index exp_question_asked_mark_recommendation_id_index on experienced_question_asked_mark (recommendation_id);
create index exp_question_set_applicant_number_agent_id_index on experienced_question_set (applicant_number, agent_id);
create index exp_question_set_agent_id_index on experienced_question_set (agent_id);
create index exp_question_set_generation_result_next_attempt_at_index on experienced_question_set (generation_result, next_attempt_at);
create index exp_question_set_pre_interview_report_id_index on experienced_question_set (pre_interview_report_id);
create index exp_question_set_base_question_set_id_index on experienced_question_set (base_question_set_id);
create index exp_question_set_persona_id_index on experienced_question_set (persona_id);
create index exp_question_type_judgment_question_type_id_index on experienced_question_type_judgment (question_type_id);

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

    alter table iv_ex_interview 
       add constraint UK_IV_EX_INTERVIEW_SRC unique (source_interview_id);

    alter table iv_ex_interview 
       add constraint UK_IV_EX_INTERVIEW_IV unique (interview_id);

    alter table iv_ex_qset 
       add constraint UK_IV_EX_QSET_INTERVIEW unique (interview_id);

    alter table iv_ex_table 
       add constraint UK_IV_EX_TABLE_KIND unique (table_kind);
create index IX_IV_FOLLOW_UP_ROOM on iv_follow_up (room_id);
create index IX_IV_INTERVIEW_CAND on iv_interview (candidate_id);
create index IX_IV_INTERVIEW_RECR on iv_interview (recruitment_id);
create index IX_IV_INTERVIEW_SCHED on iv_interview (scheduled_at);
create index IX_IV_ASSIGNEE_USER on iv_interview_assignee (user_id);

    alter table iv_interview_assignee 
       add constraint UK_IV_ASSIGNEE unique (interview_id, user_id);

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
create index IX_IV_QUESTION_INTERVIEW on iv_question (interview_id);
create index IX_IV_QBANK_JOB on iv_question_bank (job_code);
create index IX_IV_QBANK_KIND on iv_question_bank (interview_kind_id);

    alter table iv_question_feedback 
       add constraint UK_IV_Q_FEEDBACK_IV_USER unique (interview_id, user_id);

    alter table iv_report 
       add constraint UK_IV_REPORT_VERSION unique (interview_id, version_no);

    alter table iv_room 
       add constraint UK_IV_ROOM_INTERVIEW unique (interview_id);
create index IX_IV_ROOM_EVENT_ROOM on iv_room_event (room_id);
create index IX_IV_UPLOAD_BATCH_RECR on iv_upload_batch (recruitment_id);
create index IX_IV_UPLOAD_ERROR_BATCH on iv_upload_error (batch_id);

    alter table iv_user_account 
       add constraint UK_IV_USER_EMP_NO unique (employee_no);

    alter table iv_utterance 
       add constraint UK_IV_UTTERANCE_SEQ unique (room_id, seq_no);
create index new_grad_applicant_created_at_index on new_grad_applicant (recruitment_id, created_at);
create index new_grad_applicant_activity_created_at_index on new_grad_applicant_activity (recruitment_id, created_at);
create index new_grad_applicant_award_created_at_index on new_grad_applicant_award (recruitment_id, created_at);
create index new_grad_applicant_basic_created_at_index on new_grad_applicant_basic (recruitment_id, created_at);
create index new_grad_applicant_career_created_at_index on new_grad_applicant_career (recruitment_id, created_at);
create index new_grad_applicant_certificate_created_at_index on new_grad_applicant_certificate (recruitment_id, created_at);
create index new_grad_applicant_course_created_at_index on new_grad_applicant_course (recruitment_id, created_at);
create index new_grad_applicant_education_created_at_index on new_grad_applicant_education (recruitment_id, created_at);
create index new_grad_applicant_essay_created_at_index on new_grad_applicant_essay (recruitment_id, created_at);

    alter table new_grad_applicant_schedule 
       add constraint new_grad_applicant_schedule_unique_1 unique (recruitment_id, interview_kind_code, group_code, interview_order);
create index new_grad_interviewer_schedule_employee_number_index on new_grad_interviewer_schedule (employee_number);
create index new_grad_pre_interview_report_applicant_index on new_grad_pre_interview_report (recruitment_id, applicant_number);
create index new_grad_pre_interview_report_retry_index on new_grad_pre_interview_report (generation_status, next_attempt_at);
create index new_grad_question_set_index on new_grad_question (question_set_id, parent_question_id, sequence_number);
create index new_grad_question_parent_index on new_grad_question (parent_question_id);
create index new_grad_question_copied_from_index on new_grad_question (copied_from_question_id);
create index new_grad_question_question_type_id_index on new_grad_question (question_type_id);
create index new_grad_question_asked_mark_employee_number_index on new_grad_question_asked_mark (employee_number);
create index new_grad_question_set_applicant_index on new_grad_question_set (recruitment_id, agent_id, applicant_number);
create index new_grad_question_set_agent_id_index on new_grad_question_set (agent_id);
create index new_grad_question_set_retry_index on new_grad_question_set (generation_result, next_attempt_at);
create index new_grad_question_set_report_index on new_grad_question_set (pre_interview_report_id);
create index new_grad_question_set_base_index on new_grad_question_set (base_question_set_id);
create index new_grad_question_set_persona_id_index on new_grad_question_set (persona_id);
create index new_grad_question_type_judgment_question_type_id_index on new_grad_question_type_judgment (question_type_id);
create index new_grad_recruitment_status_closed_at_index on new_grad_recruitment (status, closed_at);
create index permission_assignment_permission_code_index on permission_assignment (permission_code);
create index permission_assignment_employee_number_index on permission_assignment (employee_number);
create index permission_assignment_department_code_index on permission_assignment (department_code);
create index question_bank_agent_id_index on question_bank (agent_id);
create index question_type_agent_id_priority_order_index on question_type (agent_id, priority_order);
create index report_item_agent_id_sort_order_index on report_item (agent_id, sort_order);
