CREATE ROLE auditlog_owner LOGIN PASSWORD 'auditlog';
CREATE ROLE auditlog_app LOGIN PASSWORD 'auditlog';
CREATE DATABASE auditlog OWNER auditlog_owner;

\connect auditlog
GRANT USAGE ON SCHEMA public TO auditlog_app;
