-- Hồ sơ đơn vị: dữ liệu chỉ để điền / in văn bản (Tờ trình, biên bản) và khoá file tải lên gom vào form_values_json.
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS form_values_json text;

UPDATE ees_emulation_dossiers SET form_values_json = NULLIF(jsonb_strip_nulls(jsonb_build_object(
        'proposalNumber', proposal_number,
        'proposalDate', to_char(proposal_date, 'YYYY-MM-DD'),
        'meetingMinutesNumber', meeting_minutes_number,
        'meetingDate', to_char(meeting_date, 'YYYY-MM-DD'),
        'attendeeCount', attendee_count,
        'absentCount', absent_count,
        'exceptionAttachmentUrl', exception_attachment_url,
        'scannedCollectiveReportUrl', scanned_collective_report_url,
        'scannedProposalUrl', scanned_proposal_url,
        'scannedIndividualMinutesUrl', scanned_individual_minutes_url,
        'scannedQualityMinutesUrl', scanned_quality_minutes_url,
        'scannedMinutesUrl', scanned_minutes_url,
        'scannedSummaryListUrl', scanned_summary_list_url))::text, '{}');

ALTER TABLE ees_emulation_dossiers
    DROP COLUMN IF EXISTS proposal_number,
    DROP COLUMN IF EXISTS proposal_date,
    DROP COLUMN IF EXISTS meeting_minutes_number,
    DROP COLUMN IF EXISTS meeting_date,
    DROP COLUMN IF EXISTS attendee_count,
    DROP COLUMN IF EXISTS absent_count,
    DROP COLUMN IF EXISTS exception_attachment_url,
    DROP COLUMN IF EXISTS scanned_collective_report_url,
    DROP COLUMN IF EXISTS scanned_proposal_url,
    DROP COLUMN IF EXISTS scanned_individual_minutes_url,
    DROP COLUMN IF EXISTS scanned_quality_minutes_url,
    DROP COLUMN IF EXISTS scanned_minutes_url,
    DROP COLUMN IF EXISTS scanned_summary_list_url;

-- Phiếu đơn vị: bỏ cột trùng / không đọc; trần xếp loại do kỷ luật tính lại từ hồ sơ kỷ luật khi đọc.
ALTER TABLE ees_unit_evaluations
    DROP COLUMN IF EXISTS total_self_score,
    DROP COLUMN IF EXISTS meeting_minutes_summary,
    DROP COLUMN IF EXISTS meeting_date,
    DROP COLUMN IF EXISTS attendee_count,
    DROP COLUMN IF EXISTS total_staff_count,
    DROP COLUMN IF EXISTS max_discipline_severity,
    DROP COLUMN IF EXISTS is_rating_capped,
    DROP COLUMN IF EXISTS rating_cap,
    DROP COLUMN IF EXISTS cap_reason;
