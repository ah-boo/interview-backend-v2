-- 면접 지원 백엔드 Oracle 스키마.
-- 이 파일은 자동 생성된다. 직접 고치지 말고 엔티티를 고친 뒤 ./gradlew generateOracleSchema 를 실행한다.
-- 운영 DB 에 이미 테이블이 있으면 이 파일을 통째로 실행하지 말고, 바뀐 부분만 ALTER 문으로 옮긴다(docs/database.md).

create sequence common_sequence start with 1 increment by  1;
create sequence experienced_sequence start with 1 increment by  1;
create sequence new_grad_sequence start with 1 increment by  1;
create sequence question_sequence start with 1 increment by  1;

    create table agent (
        agent_id varchar2(20 char) not null,
        track varchar2(20 char) not null,
        applicant_type varchar2(30 char) not null,
        interview_kind_code varchar2(30 char) not null,
        interview_kind_name varchar2(100 char) not null,
        is_enabled varchar2(1 char) not null,
        is_ai_enabled varchar2(1 char) not null,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (agent_id)
    );

    create table experienced_applicant (
        applicant_number varchar2(20 char) not null,
        applicant_type varchar2(30 char),
        name varchar2(50 char) not null,
        sourcing_channel varchar2(50 char),
        apply_department_code varchar2(20 char),
        apply_department_name varchar2(100 char),
        recruiter_code varchar2(30 char),
        data_base_at timestamp,
        military_service_status varchar2(20 char),
        military_period varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (applicant_number)
    );

    create table experienced_applicant_activity (
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        activity_type varchar2(30 char),
        activity_name varchar2(200 char),
        start_at timestamp,
        end_at timestamp,
        activity_detail clob,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_attachment (
        attachment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        document_type varchar2(30 char),
        file_kind varchar2(20 char) not null,
        extraction_status varchar2(20 char) not null,
        extraction_method varchar2(10 char),
        source_file_key varchar2(200 char) not null,
        file_name varchar2(255 char) not null,
        file_size number(19,0),
        file_fingerprint varchar2(64 char),
        storage_path varchar2(500 char),
        extracted_text clob,
        failure_reason varchar2(1000 char),
        extraction_round number(5) not null,
        last_attempted_at timestamp,
        extracted_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (attachment_id)
    );

    create table experienced_applicant_education (
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        education_level varchar2(30 char),
        is_final_education varchar2(1 char),
        is_integrated_phd varchar2(1 char),
        school_name varchar2(100 char),
        school_location varchar2(100 char),
        major_field varchar2(50 char),
        major_name varchar2(100 char),
        admission_at timestamp,
        graduation_at timestamp,
        graduation_status varchar2(20 char),
        advisor varchar2(50 char),
        lab_name varchar2(100 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_import (
        import_id varchar2(20 char) not null,
        import_status varchar2(20 char) not null,
        failure_reason varchar2(1000 char),
        received_applicant_count number(10,0),
        new_applicant_count number(10,0),
        existing_applicant_count number(10,0),
        untyped_applicant_count number(10,0),
        new_attachment_count number(10,0),
        received_schedule_count number(10,0),
        schedule_alert_count number(10,0),
        finished_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (import_id)
    );

    create table experienced_applicant_import_result (
        import_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        result_code varchar2(20 char) not null,
        applicant_type varchar2(30 char),
        applicant_name varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (import_id, applicant_number)
    );

    create table experienced_applicant_language_certificate (
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        category varchar2(20 char),
        certificate_name varchar2(100 char),
        language varchar2(30 char),
        grade_score varchar2(30 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_motivation (
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        item_name varchar2(200 char),
        content clob,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_research_career (
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        research_organization varchar2(100 char),
        start_at timestamp,
        end_at timestamp,
        research_title varchar2(300 char),
        research_detail clob,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (applicant_number, sequence_number)
    );

    create table experienced_applicant_work_career (
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        company_name varchar2(100 char),
        is_employed varchar2(1 char),
        join_at timestamp,
        leave_at timestamp,
        is_main_career varchar2(1 char),
        job_title varchar2(50 char),
        job_duty varchar2(100 char),
        work_country varchar2(50 char),
        responsibilities clob,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (applicant_number, sequence_number)
    );

    create table experienced_follow_up_adoption (
        recommendation_id varchar2(20 char) not null,
        employee_number varchar2(30 char) not null,
        adoption_method varchar2(20 char) not null,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recommendation_id, employee_number)
    );

    create table experienced_follow_up_recommendation (
        recommendation_id varchar2(20 char) not null,
        interview_session_id varchar2(20 char) not null,
        utterance_id varchar2(20 char),
        question_id varchar2(20 char),
        prepared_question_id varchar2(20 char),
        origin_kind varchar2(20 char) not null,
        agent_recommendation_key varchar2(50 char),
        recommendation_text varchar2(1000 char) not null,
        rationale varchar2(500 char),
        ai_model_name varchar2(100 char),
        prompt_version varchar2(30 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recommendation_id)
    );

    create table experienced_interview_kind_report (
        kind_report_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        agent_id varchar2(20 char) not null,
        pre_interview_report_id varchar2(20 char),
        is_current varchar2(1 char) not null,
        generation_status varchar2(20 char) not null,
        creation_cause varchar2(30 char) not null,
        attempt_count number(2) not null,
        last_attempted_at timestamp not null,
        next_attempt_at timestamp,
        failure_reason varchar2(1000 char),
        summary_items clob,
        check_points clob,
        career_summary clob,
        ai_model_name varchar2(100 char),
        prompt_version varchar2(30 char),
        generated_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (kind_report_id)
    );

    create table experienced_interview_report (
        interview_id varchar2(20 char) not null,
        report_status varchar2(20 char) not null,
        content clob,
        ai_model_name varchar2(100 char),
        prompt_version varchar2(30 char),
        attempt_count number(3) not null,
        last_attempted_at timestamp,
        next_attempt_at timestamp,
        failure_reason varchar2(1000 char),
        skip_reason varchar2(30 char),
        generated_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (interview_id)
    );

    create table experienced_interview_schedule (
        interview_id varchar2(20 char) not null,
        agent_id varchar2(20 char),
        applicant_number varchar2(20 char) not null,
        interview_kind_code varchar2(30 char) not null,
        match_status varchar2(20 char) not null,
        schedule_number varchar2(30 char) not null,
        start_at timestamp not null,
        end_at timestamp,
        place_name varchar2(100 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (interview_id)
    );

    create table experienced_interview_schedule_interviewer (
        interview_id varchar2(20 char) not null,
        employee_number varchar2(30 char) not null,
        knox_id varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (interview_id, employee_number)
    );

    create table experienced_interview_session (
        interview_session_id varchar2(20 char) not null,
        interview_id varchar2(20 char) not null,
        session_status varchar2(20 char) not null,
        main_interviewer_employee_number varchar2(30 char),
        speech_recognition_model_name varchar2(100 char),
        started_at timestamp,
        started_by varchar2(30 char),
        ended_at timestamp,
        ended_by varchar2(30 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (interview_session_id)
    );

    create table experienced_interview_utterance (
        utterance_id varchar2(20 char) not null,
        interview_session_id varchar2(20 char) not null,
        question_id varchar2(20 char),
        transcript_source varchar2(10 char) not null,
        sequence_number number(10,0) not null,
        speaker varchar2(20 char) not null,
        speaker_method varchar2(20 char),
        raw_text varchar2(1000 char),
        refined_text varchar2(1000 char),
        start_offset_milliseconds number(10),
        end_offset_milliseconds number(10),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (utterance_id)
    );

    create table experienced_mail_delivery (
        interview_id varchar2(20 char) not null,
        employee_number varchar2(30 char) not null,
        delivery_status varchar2(20 char) not null,
        recipient_email varchar2(200 char),
        attempt_count number(3) not null,
        last_attempted_at timestamp,
        next_attempt_at timestamp,
        failure_reason varchar2(1000 char),
        sent_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (interview_id, employee_number)
    );

    create table experienced_pre_interview_report (
        pre_interview_report_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        is_current varchar2(1 char) not null,
        generation_status varchar2(20 char) not null,
        creation_cause varchar2(30 char) not null,
        attempt_count number(2) not null,
        last_attempted_at timestamp not null,
        next_attempt_at timestamp,
        content clob,
        failure_reason varchar2(1000 char),
        ai_model_name varchar2(100 char),
        prompt_version varchar2(30 char),
        generated_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (pre_interview_report_id)
    );

    create table experienced_pre_interview_report_attachment (
        pre_interview_report_id varchar2(20 char) not null,
        attachment_id varchar2(20 char) not null,
        usage_status varchar2(20 char) not null,
        file_name varchar2(255 char) not null,
        used_extraction_round number(5),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (pre_interview_report_id, attachment_id)
    );

    create table experienced_question (
        question_id varchar2(20 char) not null,
        question_set_id varchar2(20 char) not null,
        parent_question_id varchar2(20 char),
        question_type_id varchar2(20 char),
        default_question_id varchar2(20 char),
        copied_from_question_id varchar2(20 char),
        is_fallback varchar2(1 char) not null,
        sequence_number number(3) not null,
        question_type_name varchar2(100 char),
        question_type_priority number(10,0),
        question_text varchar2(1000 char) not null,
        first_question_score number(3),
        expected_answer_types varchar2(400 char),
        evaluation_guide varchar2(400 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (question_id)
    );

    create table experienced_question_asked_mark (
        asked_mark_id varchar2(20 char) not null,
        employee_number varchar2(30 char) not null,
        question_id varchar2(20 char),
        recommendation_id varchar2(20 char),
        asked_at_sequence_number number(10,0),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (asked_mark_id)
    );

    create table experienced_question_set (
        question_set_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        agent_id varchar2(20 char) not null,
        persona_id varchar2(20 char),
        default_question_set_id varchar2(20 char),
        base_question_set_id varchar2(20 char),
        pre_interview_report_id varchar2(20 char),
        kind_report_id varchar2(20 char),
        is_current varchar2(1 char) not null,
        generation_result varchar2(20 char) not null,
        creation_cause varchar2(30 char) not null,
        regeneration_scope varchar2(20 char) not null,
        target_question_count number(2) not null,
        attempt_count number(2) not null,
        last_attempted_at timestamp not null,
        next_attempt_at timestamp,
        failure_reason varchar2(1000 char),
        ai_model_name varchar2(100 char),
        prompt_version varchar2(30 char),
        generated_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (question_set_id)
    );

    create table follow_up_setting (
        agent_id varchar2(20 char) not null,
        generation_guide clob not null,
        recommendation_count number(1) not null,
        banned_question varchar2(1000 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (agent_id)
    );

    create table new_grad_applicant (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        name varchar2(50 char) not null,
        company_name varchar2(100 char),
        recruitment_year number(4),
        recruitment_category varchar2(50 char),
        recruitment_round varchar2(20 char),
        apply_division varchar2(50 char),
        job_group varchar2(50 char),
        job_category varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number)
    );

    create table new_grad_applicant_activity (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        category_code varchar2(20 char),
        category varchar2(20 char),
        activity_type varchar2(30 char),
        start_year_month varchar2(6 char),
        end_year_month varchar2(6 char),
        activity_name varchar2(200 char),
        activity_detail clob,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number, sequence_number)
    );

    create table new_grad_applicant_award (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        award_type varchar2(20 char),
        award_year_month varchar2(6 char),
        award_name varchar2(200 char),
        award_organization varchar2(100 char),
        award_detail clob,
        season_id varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number, sequence_number)
    );

    create table new_grad_applicant_basic (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        progress_stage varchar2(50 char),
        pass_status varchar2(50 char),
        apply_division_1 varchar2(50 char),
        job_group_1 varchar2(50 char),
        major_field varchar2(50 char),
        desired_job_1 varchar2(50 char),
        desired_job_2 varchar2(50 char),
        desired_job_3 varchar2(50 char),
        desired_region_1 varchar2(50 char),
        desired_region_2 varchar2(50 char),
        desired_region_3 varchar2(50 char),
        hobby_and_skill varchar2(200 char),
        respected_person varchar2(100 char),
        respected_reason clob,
        test_type varchar2(50 char),
        job_posting_number varchar2(50 char),
        final_education varchar2(50 char),
        apply_education varchar2(50 char),
        admission_year_month varchar2(6 char),
        graduation_year_month varchar2(6 char),
        graduation_status varchar2(20 char),
        school_name varchar2(100 char),
        major_name varchar2(100 char),
        college_name varchar2(100 char),
        grade_point_maximum number(3,2),
        grade_point_earned number(3,2),
        grade_point_converted number(5,2),
        academic_note clob,
        graduate_detail_major varchar2(100 char),
        graduate_thesis_title varchar2(300 char),
        advisor varchar2(50 char),
        major_credit number(5,1),
        major_grade_point_average number(5,2),
        major_grade_point_maximum number(5,2),
        major_grade_point_converted number(5,2),
        liberal_credit number(5,1),
        liberal_grade_point_average number(5,2),
        liberal_grade_point_maximum number(5,2),
        liberal_grade_point_converted number(5,2),
        total_credit number(5,1),
        total_grade_point_average number(5,2),
        total_grade_point_maximum number(5,2),
        total_grade_point_converted number(5,2),
        main_activities clob,
        military_service_status varchar2(20 char),
        military_exemption_type varchar2(20 char),
        military_exemption_reason varchar2(200 char),
        military_branch varchar2(20 char),
        military_discharge_type varchar2(20 char),
        military_discharge_rank varchar2(20 char),
        military_enlisted_at timestamp,
        military_discharged_at timestamp,
        required_language varchar2(100 char),
        required_language_test_at timestamp,
        required_language_grade varchar2(30 char),
        required_language_test_location varchar2(100 char),
        required_language_certificate_number varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number)
    );

    create table new_grad_applicant_career (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        company_name varchar2(100 char),
        is_employed varchar2(1 char),
        join_year_month varchar2(6 char),
        leave_year_month varchar2(6 char),
        department varchar2(100 char),
        position varchar2(50 char),
        job_duty varchar2(100 char),
        location varchar2(100 char),
        is_intern varchar2(1 char),
        career_detail clob,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number, sequence_number)
    );

    create table new_grad_applicant_certificate (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        category varchar2(20 char),
        certificate_name varchar2(100 char),
        certificate_grade varchar2(30 char),
        score number(6,1),
        maximum_score number(6,1),
        acquired_at timestamp,
        certificate_number varchar2(50 char),
        test_location varchar2(100 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number, sequence_number)
    );

    create table new_grad_applicant_course (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        course_type varchar2(20 char),
        grade_year number(2),
        course_year number(4),
        semester varchar2(10 char),
        course_name varchar2(100 char),
        credit number(3,1),
        grade varchar2(5 char),
        remark varchar2(200 char),
        school_name varchar2(100 char),
        major_field varchar2(50 char),
        major_name varchar2(100 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number, sequence_number)
    );

    create table new_grad_applicant_education (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        sequence_number number(10,0) not null,
        education_level varchar2(30 char),
        admission_year_month varchar2(6 char),
        graduation_year_month varchar2(6 char),
        graduation_status varchar2(20 char),
        school_code varchar2(20 char),
        school_name varchar2(100 char),
        is_apply_education varchar2(1 char),
        major_field varchar2(50 char),
        major_name varchar2(100 char),
        college_name varchar2(100 char),
        grade_point_maximum number(3,2),
        grade_point_earned number(3,2),
        grade_point_converted number(5,2),
        academic_note clob,
        graduate_detail_major varchar2(100 char),
        graduate_thesis_title varchar2(300 char),
        advisor varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number, sequence_number)
    );

    create table new_grad_applicant_essay (
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        rw varchar2(50 char),
        essay_topic_1 varchar2(500 char),
        essay_1 clob,
        essay_topic_2 varchar2(500 char),
        essay_2 clob,
        essay_topic_3 varchar2(500 char),
        essay_3 clob,
        essay_topic_4 varchar2(500 char),
        essay_4 clob,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, applicant_number)
    );

    create table new_grad_applicant_schedule (
        recruitment_id varchar2(20 char) not null,
        interview_kind_code varchar2(30 char) not null,
        applicant_number varchar2(20 char) not null,
        group_code varchar2(30 char) not null,
        interview_order number(5) not null,
        time_slot varchar2(10 char),
        file_applicant_name varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, interview_kind_code, applicant_number)
    );

    create table new_grad_interview_kind_report (
        kind_report_id varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        agent_id varchar2(20 char) not null,
        pre_interview_report_id varchar2(20 char),
        is_current varchar2(1 char) not null,
        generation_status varchar2(20 char) not null,
        creation_cause varchar2(30 char) not null,
        needs_regeneration varchar2(1 char) not null,
        attempt_count number(2) not null,
        last_attempted_at timestamp not null,
        next_attempt_at timestamp,
        failure_reason varchar2(1000 char),
        summary_items clob,
        check_points clob,
        career_summary clob,
        ai_model_name varchar2(100 char),
        prompt_version varchar2(30 char),
        generated_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (kind_report_id)
    );

    create table new_grad_interviewer_group (
        recruitment_id varchar2(20 char) not null,
        interview_kind_code varchar2(30 char) not null,
        group_code varchar2(30 char) not null,
        interview_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, interview_kind_code, group_code)
    );

    create table new_grad_interviewer_schedule (
        recruitment_id varchar2(20 char) not null,
        interview_kind_code varchar2(30 char) not null,
        group_code varchar2(30 char) not null,
        employee_number varchar2(30 char) not null,
        knox_id varchar2(50 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id, interview_kind_code, group_code, employee_number)
    );

    create table new_grad_pre_interview_report (
        pre_interview_report_id varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        is_current varchar2(1 char) not null,
        generation_status varchar2(20 char) not null,
        creation_cause varchar2(30 char) not null,
        needs_regeneration varchar2(1 char) not null,
        attempt_count number(2) not null,
        last_attempted_at timestamp not null,
        next_attempt_at timestamp,
        content clob,
        failure_reason varchar2(1000 char),
        ai_model_name varchar2(100 char),
        prompt_version varchar2(30 char),
        generated_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (pre_interview_report_id)
    );

    create table new_grad_question (
        question_id varchar2(20 char) not null,
        question_set_id varchar2(20 char) not null,
        parent_question_id varchar2(20 char),
        question_type_id varchar2(20 char),
        default_question_id varchar2(20 char),
        copied_from_question_id varchar2(20 char),
        is_fallback varchar2(1 char) not null,
        sequence_number number(3) not null,
        question_type_name varchar2(100 char),
        question_type_priority number(10,0),
        question_text varchar2(1000 char) not null,
        first_question_score number(3),
        expected_answer_types varchar2(400 char),
        evaluation_guide varchar2(400 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (question_id)
    );

    create table new_grad_question_asked_mark (
        question_id varchar2(20 char) not null,
        employee_number varchar2(30 char) not null,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (question_id, employee_number)
    );

    create table new_grad_question_set (
        question_set_id varchar2(20 char) not null,
        recruitment_id varchar2(20 char) not null,
        applicant_number varchar2(20 char) not null,
        agent_id varchar2(20 char) not null,
        persona_id varchar2(20 char),
        default_question_set_id varchar2(20 char),
        base_question_set_id varchar2(20 char),
        pre_interview_report_id varchar2(20 char),
        kind_report_id varchar2(20 char),
        is_current varchar2(1 char) not null,
        generation_result varchar2(20 char) not null,
        creation_cause varchar2(30 char) not null,
        regeneration_scope varchar2(20 char) not null,
        needs_regeneration varchar2(1 char) not null,
        target_question_count number(2) not null,
        attempt_count number(2) not null,
        last_attempted_at timestamp not null,
        next_attempt_at timestamp,
        failure_reason varchar2(1000 char),
        ai_model_name varchar2(100 char),
        prompt_version varchar2(30 char),
        generated_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (question_set_id)
    );

    create table new_grad_recruitment (
        recruitment_id varchar2(20 char) not null,
        applicant_type varchar2(30 char) not null,
        status varchar2(20 char) not null,
        recruitment_name varchar2(60 char) not null,
        interview_start_date date,
        interview_end_date date,
        regeneration_scheduled_at timestamp,
        regeneration_requested_at timestamp,
        regeneration_requested_by varchar2(30 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (recruitment_id)
    );

    create table permission (
        permission_code varchar2(30 char) not null,
        is_enabled varchar2(1 char) not null,
        permission_name varchar2(100 char) not null,
        description varchar2(1000 char),
        sort_order number(10,0) not null,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (permission_code)
    );

    create table permission_assignment (
        permission_assignment_id varchar2(20 char) not null,
        permission_code varchar2(30 char) not null,
        employee_number varchar2(30 char),
        department_code varchar2(30 char),
        grant_source varchar2(30 char) not null,
        start_at timestamp not null,
        end_at timestamp,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (permission_assignment_id)
    );

    create table persona (
        persona_id varchar2(20 char) not null,
        is_enabled varchar2(1 char) not null,
        persona_name varchar2(100 char) not null,
        description varchar2(1000 char) not null,
        interview_style varchar2(1000 char) not null,
        question_length varchar2(10 char) not null,
        follow_up_guide varchar2(1000 char),
        guard_rule varchar2(1000 char),
        badge_tone varchar2(30 char) not null,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (persona_id)
    );

    create table question_generation_setting (
        agent_id varchar2(20 char) not null,
        max_question_count number(2) not null,
        expected_follow_up_count number(1) not null,
        banned_question varchar2(1000 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (agent_id)
    );

    create table question_type (
        question_type_id varchar2(20 char) not null,
        agent_id varchar2(20 char) not null,
        is_enabled varchar2(1 char) not null,
        is_fill_only varchar2(1 char) not null,
        sort_order number(10,0) not null,
        priority_rank number(10,0) not null,
        group_name varchar2(50 char),
        question_type_name varchar2(100 char) not null,
        description varchar2(500 char) not null,
        purpose varchar2(200 char),
        generation_criteria clob not null,
        target_kind varchar2(10 char) not null,
        target_rule varchar2(1000 char),
        unsure_action varchar2(10 char) not null,
        question_examples varchar2(1000 char),
        fallback_question varchar2(500 char),
        banned_question varchar2(1000 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (question_type_id)
    );

    create table report_item (
        report_item_id varchar2(20 char) not null,
        agent_id varchar2(20 char) not null,
        sort_order number(10,0) not null,
        item_name varchar2(100 char) not null,
        description varchar2(500 char),
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (report_item_id)
    );

    create table report_setting (
        agent_id varchar2(20 char) not null,
        include_good varchar2(1 char) not null,
        include_weak varchar2(1 char) not null,
        include_unknown varchar2(1 char) not null,
        include_quote varchar2(1 char) not null,
        writing_guide clob not null,
        created_by varchar2(30 char) not null,
        created_at timestamp not null,
        updated_by varchar2(30 char) not null,
        updated_at timestamp not null,
        is_deleted varchar2(1 char) not null,
        primary key (agent_id)
    );
create index agent_applicant_type_index on agent (applicant_type);
create index exp_applicant_attachment_applicant_number_index on experienced_applicant_attachment (applicant_number, sequence_number);
create index exp_applicant_import_created_at_index on experienced_applicant_import (created_at);
create index exp_applicant_import_result_applicant_number_index on experienced_applicant_import_result (applicant_number);
create index exp_follow_up_recommendation_agent_key_index on experienced_follow_up_recommendation (interview_session_id, agent_recommendation_key);
create index exp_follow_up_recommendation_utterance_id_index on experienced_follow_up_recommendation (utterance_id);
create index exp_follow_up_recommendation_question_id_index on experienced_follow_up_recommendation (question_id);
create index exp_follow_up_recommendation_prepared_question_id_index on experienced_follow_up_recommendation (prepared_question_id);
create index exp_interview_kind_report_applicant_number_index on experienced_interview_kind_report (applicant_number);
create index exp_interview_kind_report_agent_id_index on experienced_interview_kind_report (agent_id);
create index exp_interview_kind_report_pre_interview_report_id_index on experienced_interview_kind_report (pre_interview_report_id);
create index exp_interview_kind_report_generation_status_next_attempt_at_index on experienced_interview_kind_report (generation_status, next_attempt_at);
create index exp_interview_report_report_status_next_attempt_at_index on experienced_interview_report (report_status, next_attempt_at);
create index exp_interview_schedule_applicant_number_index on experienced_interview_schedule (applicant_number);
create index exp_interview_schedule_start_at_index on experienced_interview_schedule (start_at);
create index exp_interview_schedule_agent_id_index on experienced_interview_schedule (agent_id);

    alter table experienced_interview_schedule 
       add constraint exp_interview_schedule_source_unique unique (schedule_number);
create index exp_interview_schedule_interviewer_employee_number_index on experienced_interview_schedule_interviewer (employee_number);
create index exp_interview_session_interview_id_index on experienced_interview_session (interview_id);
create index exp_interview_utterance_question_id_index on experienced_interview_utterance (question_id);

    alter table experienced_interview_utterance 
       add constraint exp_interview_utterance_order_unique unique (interview_session_id, transcript_source, sequence_number);
create index exp_mail_delivery_delivery_status_next_attempt_at_index on experienced_mail_delivery (delivery_status, next_attempt_at);
create index exp_pre_interview_report_applicant_number_index on experienced_pre_interview_report (applicant_number);
create index exp_pre_interview_report_generation_status_next_attempt_at_index on experienced_pre_interview_report (generation_status, next_attempt_at);
create index exp_pre_interview_report_attachment_attachment_id_index on experienced_pre_interview_report_attachment (attachment_id);
create index exp_question_set_index on experienced_question (question_set_id, parent_question_id, sequence_number);
create index exp_question_parent_question_id_index on experienced_question (parent_question_id);
create index exp_question_copied_from_question_id_index on experienced_question (copied_from_question_id);
create index exp_question_default_question_id_index on experienced_question (default_question_id);
create index exp_question_question_type_id_index on experienced_question (question_type_id);
create index exp_question_asked_mark_question_index on experienced_question_asked_mark (employee_number, question_id);
create index exp_question_asked_mark_recommendation_index on experienced_question_asked_mark (employee_number, recommendation_id);
create index exp_question_asked_mark_question_id_index on experienced_question_asked_mark (question_id);
create index exp_question_asked_mark_recommendation_id_index on experienced_question_asked_mark (recommendation_id);
create index exp_question_set_applicant_number_agent_id_index on experienced_question_set (applicant_number, agent_id);
create index exp_question_set_agent_id_index on experienced_question_set (agent_id);
create index exp_question_set_generation_result_next_attempt_at_index on experienced_question_set (generation_result, next_attempt_at);
create index exp_question_set_pre_interview_report_id_index on experienced_question_set (pre_interview_report_id);
create index exp_question_set_kind_report_id_index on experienced_question_set (kind_report_id);
create index exp_question_set_base_question_set_id_index on experienced_question_set (base_question_set_id);
create index exp_question_set_persona_id_index on experienced_question_set (persona_id);
create index exp_question_set_default_question_set_id_index on experienced_question_set (default_question_set_id);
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
create index new_grad_interview_kind_report_recruitment_id_applicant_number_index on new_grad_interview_kind_report (recruitment_id, applicant_number);
create index new_grad_interview_kind_report_agent_id_index on new_grad_interview_kind_report (agent_id);
create index new_grad_interview_kind_report_pre_interview_report_id_index on new_grad_interview_kind_report (pre_interview_report_id);
create index new_grad_interview_kind_report_generation_status_next_attempt_at_index on new_grad_interview_kind_report (generation_status, next_attempt_at);
create index new_grad_interviewer_schedule_employee_number_index on new_grad_interviewer_schedule (employee_number);
create index new_grad_pre_interview_report_recruitment_id_applicant_number_index on new_grad_pre_interview_report (recruitment_id, applicant_number);
create index new_grad_pre_interview_report_generation_status_next_attempt_at_index on new_grad_pre_interview_report (generation_status, next_attempt_at);
create index new_grad_question_set_index on new_grad_question (question_set_id, parent_question_id, sequence_number);
create index new_grad_question_parent_question_id_index on new_grad_question (parent_question_id);
create index new_grad_question_copied_from_question_id_index on new_grad_question (copied_from_question_id);
create index new_grad_question_default_question_id_index on new_grad_question (default_question_id);
create index new_grad_question_question_type_id_index on new_grad_question (question_type_id);
create index new_grad_question_asked_mark_employee_number_index on new_grad_question_asked_mark (employee_number);
create index new_grad_question_set_recruitment_id_agent_id_applicant_number_index on new_grad_question_set (recruitment_id, agent_id, applicant_number);
create index new_grad_question_set_agent_id_index on new_grad_question_set (agent_id);
create index new_grad_question_set_generation_result_next_attempt_at_index on new_grad_question_set (generation_result, next_attempt_at);
create index new_grad_question_set_pre_interview_report_id_index on new_grad_question_set (pre_interview_report_id);
create index new_grad_question_set_kind_report_id_index on new_grad_question_set (kind_report_id);
create index new_grad_question_set_base_question_set_id_index on new_grad_question_set (base_question_set_id);
create index new_grad_question_set_persona_id_index on new_grad_question_set (persona_id);
create index new_grad_question_set_default_question_set_id_index on new_grad_question_set (default_question_set_id);
create index new_grad_recruitment_status_interview_end_date_index on new_grad_recruitment (status, interview_end_date);
create index permission_assignment_employee_number_index on permission_assignment (employee_number);
create index permission_assignment_department_code_index on permission_assignment (department_code);

    alter table permission_assignment 
       add constraint permission_assignment_target_unique unique (permission_code, employee_number, department_code, grant_source);
create index question_type_agent_id_sort_order_index on question_type (agent_id, sort_order);
create index report_item_agent_id_sort_order_index on report_item (agent_id, sort_order);
