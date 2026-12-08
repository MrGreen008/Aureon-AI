CREATE TABLE evidence_documents (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    file_name VARCHAR(180) NOT NULL,
    media_type VARCHAR(32) NOT NULL,
    contents BYTEA NOT NULL CHECK (octet_length(contents) BETWEEN 1 AND 10485760),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX evidence_owner_idx ON evidence_documents(owner_id);

CREATE TABLE saved_cases (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    title VARCHAR(160) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'in_progress', 'resolved')),
    revision INTEGER NOT NULL DEFAULT 1,
    source_request_id UUID,
    document_ids UUID[] NOT NULL DEFAULT '{}',
    actions JSONB NOT NULL DEFAULT '[]',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX case_owner_idx ON saved_cases(owner_id, updated_at DESC, id DESC);

CREATE TABLE workflow_requests (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    case_id UUID REFERENCES saved_cases(id) ON DELETE CASCADE,
    input TEXT,
    requested_language VARCHAR(2),
    status VARCHAR(20) NOT NULL DEFAULT 'queued' CHECK (status IN ('queued', 'running', 'succeeded', 'partial', 'failed')),
    document_ids UUID[] NOT NULL DEFAULT '{}',
    progress JSONB NOT NULL DEFAULT '{}',
    result JSONB,
    lease_id UUID,
    lease_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at TIMESTAMPTZ
);
CREATE INDEX workflow_owner_idx ON workflow_requests(owner_id, created_at DESC, id DESC);
CREATE INDEX workflow_queue_idx ON workflow_requests(created_at) WHERE status IN ('queued', 'running');

CREATE TABLE request_keys (
    owner_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    operation VARCHAR(24) NOT NULL,
    key VARCHAR(128) NOT NULL,
    fingerprint CHAR(64) NOT NULL,
    resource_id UUID NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP + INTERVAL '24 hours',
    PRIMARY KEY (owner_id, operation, key)
);
