CREATE TABLE IF NOT EXISTS core.private_files(
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), owner_id uuid NOT NULL REFERENCES core.users,
 label text NOT NULL, content bytea NOT NULL CHECK(octet_length(content) BETWEEN 1 AND 1048576),
 created_at timestamptz DEFAULT now());