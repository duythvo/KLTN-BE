-- Drop tables nothing uses: the removed v1 form engine and entities never wired to a service.
DROP TABLE IF EXISTS form_data CASCADE;
DROP TABLE IF EXISTS form_field CASCADE;
DROP TABLE IF EXISTS template_field CASCADE;
DROP TABLE IF EXISTS digital_signature CASCADE;
DROP TABLE IF EXISTS user_signature_profile CASCADE;
DROP TABLE IF EXISTS report_innovation_detail CASCADE;
DROP TABLE IF EXISTS reports CASCADE;
DROP TABLE IF EXISTS review_comment CASCADE;
DROP TABLE IF EXISTS regulation CASCADE;
