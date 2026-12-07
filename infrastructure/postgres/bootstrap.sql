\set ON_ERROR_STOP on
\getenv core_password AUREON_CORE_DB_PASSWORD

SELECT 'CREATE ROLE aureon_core'
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'aureon_core')
\gexec

ALTER ROLE aureon_core LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD :'core_password';

SELECT 'CREATE DATABASE aureon_core OWNER aureon_core'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'aureon_core')
\gexec

REVOKE CONNECT ON DATABASE aureon_core FROM PUBLIC;
