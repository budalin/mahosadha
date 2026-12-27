CREATE EXTENSION IF NOT EXISTS citext;
CREATE TABLE invites (id uuid PRIMARY KEY, email citext NOT NULL UNIQUE, role text NOT NULL CHECK(role IN ('ADMIN','DEVELOPER')), active boolean NOT NULL DEFAULT true, invited_by uuid, created_at timestamptz NOT NULL DEFAULT now());
CREATE TABLE users (id uuid PRIMARY KEY, google_sub text UNIQUE NOT NULL, email citext NOT NULL UNIQUE, display_name text NOT NULL, avatar_url text, role text NOT NULL CHECK(role IN ('ADMIN','DEVELOPER')), active boolean NOT NULL DEFAULT true, created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now());
ALTER TABLE invites ADD CONSTRAINT fk_inviter FOREIGN KEY(invited_by) REFERENCES users(id);
CREATE TABLE issue_types (slug text PRIMARY KEY, name text NOT NULL);
CREATE TABLE categories (slug text PRIMARY KEY, name text NOT NULL);
CREATE TABLE environments (slug text PRIMARY KEY, name text NOT NULL);
INSERT INTO issue_types VALUES ('bug','Bug'),('incident','Incident'),('performance','Performance'),('configuration','Configuration'),('integration','Integration'),('technical-debt','Technical Debt');
INSERT INTO categories VALUES ('backend','Backend'),('database','Database'),('infrastructure','Infrastructure'),('security','Security'),('networking','Networking'),('devops','DevOps'),('frontend','Frontend');
INSERT INTO environments VALUES ('development','Development'),('sit','SIT'),('uat','UAT'),('production','Production');
CREATE TABLE microservices (id uuid PRIMARY KEY, name text NOT NULL UNIQUE, description text NOT NULL DEFAULT '', owner_team text NOT NULL DEFAULT '', repository_url text, documentation_url text, technology_stack text NOT NULL DEFAULT '', environment_details text NOT NULL DEFAULT '', created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now());
CREATE TABLE issues (
  id uuid PRIMARY KEY, title text NOT NULL, description jsonb NOT NULL, root_cause jsonb, resolution jsonb, troubleshooting jsonb, prevention jsonb,
  type_id text NOT NULL REFERENCES issue_types(slug), category_id text NOT NULL REFERENCES categories(slug), environment_id text NOT NULL REFERENCES environments(slug),
  status text NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','ARCHIVED')),
  creator_id uuid NOT NULL REFERENCES users(id), modified_by uuid NOT NULL REFERENCES users(id),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(), archived_at timestamptz,
  version bigint NOT NULL DEFAULT 1, search_text text NOT NULL DEFAULT '',
  search_vector tsvector GENERATED ALWAYS AS (to_tsvector('english', title || ' ' || search_text)) STORED
);
CREATE INDEX idx_issue_search ON issues USING gin(search_vector);
CREATE INDEX idx_issue_updated ON issues(status,updated_at DESC,id);
CREATE INDEX idx_issue_created ON issues(status,created_at DESC,id);
CREATE INDEX idx_issue_facets ON issues(type_id,category_id,environment_id);
CREATE TABLE issue_revisions (id uuid PRIMARY KEY, issue_id uuid NOT NULL REFERENCES issues(id), version bigint NOT NULL, actor_id uuid NOT NULL REFERENCES users(id), action text NOT NULL, snapshot jsonb NOT NULL, created_at timestamptz NOT NULL DEFAULT now());
CREATE INDEX idx_revision_issue ON issue_revisions(issue_id,created_at DESC);
CREATE TABLE labels (id uuid PRIMARY KEY, name text NOT NULL, normalized_name text NOT NULL UNIQUE);
CREATE TABLE issue_labels (issue_id uuid NOT NULL REFERENCES issues(id), label_id uuid NOT NULL REFERENCES labels(id), PRIMARY KEY(issue_id,label_id));
CREATE INDEX idx_issue_labels_label ON issue_labels(label_id,issue_id);
CREATE TABLE issue_microservices (issue_id uuid NOT NULL REFERENCES issues(id), microservice_id uuid NOT NULL REFERENCES microservices(id), PRIMARY KEY(issue_id,microservice_id));
CREATE INDEX idx_issue_services_service ON issue_microservices(microservice_id,issue_id);
CREATE TABLE related_issues (issue_id uuid NOT NULL REFERENCES issues(id), related_issue_id uuid NOT NULL REFERENCES issues(id), PRIMARY KEY(issue_id,related_issue_id), CHECK(issue_id < related_issue_id));
CREATE TABLE likes (issue_id uuid NOT NULL REFERENCES issues(id), user_id uuid NOT NULL REFERENCES users(id), created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(issue_id,user_id));
CREATE TABLE comments (id uuid PRIMARY KEY, issue_id uuid NOT NULL REFERENCES issues(id), author_id uuid NOT NULL REFERENCES users(id), body text NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(), deleted_at timestamptz);
CREATE INDEX idx_comments_issue ON comments(issue_id,created_at,id);
CREATE TABLE issue_views (issue_id uuid NOT NULL REFERENCES issues(id), user_id uuid NOT NULL REFERENCES users(id), view_date date NOT NULL, PRIMARY KEY(issue_id,user_id,view_date));
CREATE INDEX idx_views_day ON issue_views(view_date,issue_id);
CREATE TABLE issue_images (id uuid PRIMARY KEY, issue_id uuid NOT NULL REFERENCES issues(id), uploader_id uuid NOT NULL REFERENCES users(id), storage_key text NOT NULL UNIQUE, mime_type text NOT NULL, byte_size bigint NOT NULL, created_at timestamptz NOT NULL DEFAULT now());
CREATE TABLE write_rate_limits (user_id uuid NOT NULL REFERENCES users(id), window_start bigint NOT NULL, request_count int NOT NULL, PRIMARY KEY(user_id,window_start));
CREATE TABLE SPRING_SESSION (PRIMARY_ID char(36) NOT NULL PRIMARY KEY, SESSION_ID char(36) NOT NULL UNIQUE, CREATION_TIME bigint NOT NULL, LAST_ACCESS_TIME bigint NOT NULL, MAX_INACTIVE_INTERVAL int NOT NULL, EXPIRY_TIME bigint NOT NULL, PRINCIPAL_NAME varchar(100));
CREATE INDEX SPRING_SESSION_IX1 ON SPRING_SESSION(EXPIRY_TIME);
CREATE INDEX SPRING_SESSION_IX2 ON SPRING_SESSION(PRINCIPAL_NAME);
CREATE TABLE SPRING_SESSION_ATTRIBUTES (SESSION_PRIMARY_ID char(36) NOT NULL REFERENCES SPRING_SESSION(PRIMARY_ID) ON DELETE CASCADE, ATTRIBUTE_NAME varchar(200) NOT NULL, ATTRIBUTE_BYTES bytea NOT NULL, PRIMARY KEY(SESSION_PRIMARY_ID,ATTRIBUTE_NAME));
