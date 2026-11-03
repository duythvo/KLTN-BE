-- ============================================================================
-- V1_0__baseline_schema.sql
-- Baseline database schema for existing Innovation & Council system
-- ============================================================================

-- 1. Departments
CREATE TABLE IF NOT EXISTS departments (
    department_id VARCHAR(36) PRIMARY KEY,
    department_name VARCHAR(255) NOT NULL,
    department_code VARCHAR(50) NOT NULL UNIQUE,
    description TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 2. Roles & Permissions
CREATE TABLE IF NOT EXISTS roles (
    name VARCHAR(50) PRIMARY KEY,
    description VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS permissions (
    name VARCHAR(100) PRIMARY KEY,
    description VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS role_permissions (
    role_name VARCHAR(50) NOT NULL,
    permission_name VARCHAR(100) NOT NULL,
    PRIMARY KEY (role_name, permission_name),
    CONSTRAINT fk_rp_role FOREIGN KEY (role_name) REFERENCES roles(name) ON DELETE CASCADE,
    CONSTRAINT fk_rp_perm FOREIGN KEY (permission_name) REFERENCES permissions(name) ON DELETE CASCADE
);

-- 3. Users
CREATE TABLE IF NOT EXISTS users (
    user_id VARCHAR(36) PRIMARY KEY,
    personal_id VARCHAR(50) NOT NULL UNIQUE,
    full_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    phone_number VARCHAR(20),
    password VARCHAR(255) NOT NULL,
    department_id VARCHAR(36),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_department FOREIGN KEY (department_id) REFERENCES departments(department_id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS user_roles (
    user_id VARCHAR(36) NOT NULL,
    role_name VARCHAR(50) NOT NULL,
    PRIMARY KEY (user_id, role_name),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_ur_role FOREIGN KEY (role_name) REFERENCES roles(name) ON DELETE CASCADE
);

-- 4. Innovation Rounds & Decision
CREATE TABLE IF NOT EXISTS innovation_rounds (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    start_date TIMESTAMP,
    end_date TIMESTAMP,
    acedamic_year VARCHAR(50),
    innovation_round_status VARCHAR(50) DEFAULT 'DRAFT',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE TABLE IF NOT EXISTS innovation_decision (
    id VARCHAR(36) PRIMARY KEY,
    decision_number VARCHAR(100),
    title VARCHAR(255),
    decision_date TIMESTAMP,
    round_id VARCHAR(36),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_decision_round FOREIGN KEY (round_id) REFERENCES innovation_rounds(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS scoring_criteria (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    max_score INTEGER NOT NULL,
    decision_id VARCHAR(36),
    CONSTRAINT fk_criteria_decision FOREIGN KEY (decision_id) REFERENCES innovation_decision(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS sub_criteria (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    max_score INTEGER NOT NULL,
    criteria_id VARCHAR(36),
    CONSTRAINT fk_sub_criteria FOREIGN KEY (criteria_id) REFERENCES scoring_criteria(id) ON DELETE CASCADE
);

-- 5. Form Templates & Fields
CREATE TABLE IF NOT EXISTS form_template (
    id VARCHAR(36) PRIMARY KEY,
    template_name VARCHAR(255) NOT NULL,
    template_code VARCHAR(100),
    description TEXT,
    round_id VARCHAR(36),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    CONSTRAINT fk_template_round FOREIGN KEY (round_id) REFERENCES innovation_rounds(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS form_field (
    id VARCHAR(36) PRIMARY KEY,
    field_key VARCHAR(100) NOT NULL,
    label VARCHAR(255) NOT NULL,
    field_type VARCHAR(50) NOT NULL,
    required BOOLEAN DEFAULT FALSE,
    order_index INTEGER DEFAULT 0,
    placeholder VARCHAR(255),
    description TEXT,
    default_value TEXT,
    options TEXT,
    table_columns TEXT,
    form_template_id VARCHAR(36),
    CONSTRAINT fk_field_template FOREIGN KEY (form_template_id) REFERENCES form_template(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS template_version (
    id VARCHAR(36) PRIMARY KEY,
    template_id VARCHAR(36) NOT NULL,
    version_number INTEGER NOT NULL,
    file_path VARCHAR(500),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_version_template FOREIGN KEY (template_id) REFERENCES form_template(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS template_field (
    id VARCHAR(36) PRIMARY KEY,
    template_version_id VARCHAR(36) NOT NULL,
    field_key VARCHAR(100) NOT NULL,
    paragraph_index INTEGER,
    run_index INTEGER,
    start_offset INTEGER,
    end_offset INTEGER,
    table_index INTEGER,
    sample_row_index INTEGER,
    data_type VARCHAR(50),
    CONSTRAINT fk_tf_version FOREIGN KEY (template_version_id) REFERENCES template_version(id) ON DELETE CASCADE
);

-- 6. Innovations
CREATE TABLE IF NOT EXISTS innovations (
    id VARCHAR(36) PRIMARY KEY,
    title VARCHAR(500) NOT NULL,
    description TEXT,
    status VARCHAR(50) NOT NULL DEFAULT 'DRAFT',
    round_id VARCHAR(36),
    department_id VARCHAR(36),
    user_id VARCHAR(36),
    created_by VARCHAR(100),
    update_by VARCHAR(100),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_innovation_round FOREIGN KEY (round_id) REFERENCES innovation_rounds(id) ON DELETE SET NULL,
    CONSTRAINT fk_innovation_dept FOREIGN KEY (department_id) REFERENCES departments(department_id) ON DELETE SET NULL,
    CONSTRAINT fk_innovation_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS form_data (
    id VARCHAR(36) PRIMARY KEY,
    innovation_id VARCHAR(36) NOT NULL,
    form_field_id VARCHAR(36),
    form_template_id VARCHAR(36),
    value JSONB,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_fd_innovation FOREIGN KEY (innovation_id) REFERENCES innovations(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS attachments (
    id VARCHAR(36) PRIMARY KEY,
    file_name VARCHAR(255) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    file_size BIGINT,
    file_type VARCHAR(50),
    innovation_id VARCHAR(36),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_attachment_innovation FOREIGN KEY (innovation_id) REFERENCES innovations(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS co_innovation (
    id VARCHAR(36) PRIMARY KEY,
    innovation_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    contribution_percentage INTEGER,
    CONSTRAINT fk_ci_innovation FOREIGN KEY (innovation_id) REFERENCES innovations(id) ON DELETE CASCADE,
    CONSTRAINT fk_ci_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);

-- 7. Councils & Reviews
CREATE TABLE IF NOT EXISTS councils (
    council_id VARCHAR(36) PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    finish_at TIMESTAMP,
    review_council_level VARCHAR(50) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'NEW',
    department_id VARCHAR(36),
    round_id VARCHAR(36),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT DEFAULT 0,
    CONSTRAINT fk_council_department FOREIGN KEY (department_id) REFERENCES departments(department_id) ON DELETE SET NULL,
    CONSTRAINT fk_council_round FOREIGN KEY (round_id) REFERENCES innovation_rounds(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS council_member (
    council_member_id VARCHAR(36) PRIMARY KEY,
    council_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    role VARCHAR(50) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_council_member_user UNIQUE (council_id, user_id),
    CONSTRAINT fk_council_member_council FOREIGN KEY (council_id) REFERENCES councils(council_id) ON DELETE CASCADE,
    CONSTRAINT fk_council_member_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS council_innovations (
    id VARCHAR(36) PRIMARY KEY,
    council_id VARCHAR(36) NOT NULL,
    innovation_id VARCHAR(36) NOT NULL,
    assigned_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    assigned_by VARCHAR(100),
    CONSTRAINT uk_council_innovation UNIQUE (council_id, innovation_id),
    CONSTRAINT fk_council_innovation_council FOREIGN KEY (council_id) REFERENCES councils(council_id) ON DELETE CASCADE,
    CONSTRAINT fk_council_innovation_innovation FOREIGN KEY (innovation_id) REFERENCES innovations(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS review_score (
    review_score_id VARCHAR(36) PRIMARY KEY,
    content JSONB,
    score_level VARCHAR(255),
    actual_score INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    innovation_id VARCHAR(36),
    innovation_decision_id VARCHAR(36),
    council_member_id VARCHAR(36),
    CONSTRAINT uk_review_score_member_innovation UNIQUE (council_member_id, innovation_id),
    CONSTRAINT fk_review_score_council_member FOREIGN KEY (council_member_id) REFERENCES council_member(council_member_id) ON DELETE CASCADE
);

-- 8. Generated Documents & Regulations
CREATE TABLE IF NOT EXISTS generated_documents (
    id VARCHAR(36) PRIMARY KEY,
    file_name VARCHAR(255) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    file_type VARCHAR(50),
    innovation_id VARCHAR(36),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_gendoc_innovation FOREIGN KEY (innovation_id) REFERENCES innovations(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS regulation (
    id VARCHAR(36) PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    content TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

