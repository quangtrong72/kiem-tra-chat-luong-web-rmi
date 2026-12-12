-- ============================================================================
-- Distributed Uptime & SEO Checker - PostgreSQL Database Schema
-- ============================================================================

CREATE TABLE IF NOT EXISTS workers (
    id SERIAL PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(100) NOT NULL,
    node_name VARCHAR(100) NOT NULL,
    region VARCHAR(50)
);

CREATE TABLE IF NOT EXISTS scan_jobs (
    id SERIAL PRIMARY KEY,
    job_name VARCHAR(150),
    scan_mode VARCHAR(30),
    total_urls INT,
    completed_urls INT DEFAULT 0,
    status VARCHAR(20),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS scan_results (
    id SERIAL PRIMARY KEY,
    job_id INT REFERENCES scan_jobs(id) ON DELETE CASCADE,
    worker_id INT,
    worker_name VARCHAR(100),
    url TEXT,
    resolved_ip VARCHAR(64),
    dns_lookup_ms BIGINT,
    host_reachable BOOLEAN,
    http_status INT,
    response_time_ms BIGINT,
    ssl_valid BOOLEAN,
    ssl_days_remaining INT,
    seo_title VARCHAR(255),
    has_meta_description BOOLEAN,
    h1_count INT,
    seo_score INT,
    seo_grade VARCHAR(5),
    error_message TEXT,
    checked_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_scan_results_job_id ON scan_results(job_id);
CREATE INDEX IF NOT EXISTS idx_scan_results_worker_id ON scan_results(worker_id);

-- Seed 3 test worker accounts
INSERT INTO workers (username, password, node_name, region)
VALUES
    ('worker1', '123456', 'Node Da Nang', 'Da Nang'),
    ('worker2', '123456', 'Node Ha Noi', 'Ha Noi'),
    ('worker3', '123456', 'Node HCM', 'Ho Chi Minh')
ON CONFLICT (username) DO NOTHING;
