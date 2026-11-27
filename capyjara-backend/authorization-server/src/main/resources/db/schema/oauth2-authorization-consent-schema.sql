-- Baseline: Spring Security Authorization Server 7.0.9 official schema.
-- Review this file against the upstream schema whenever Spring Security is upgraded.
CREATE TABLE oauth2_authorization_consent (
    registered_client_id varchar(100) NOT NULL,
    principal_name varchar(200) NOT NULL,
    authorities varchar(1000) NOT NULL,
    PRIMARY KEY (registered_client_id, principal_name)
);
