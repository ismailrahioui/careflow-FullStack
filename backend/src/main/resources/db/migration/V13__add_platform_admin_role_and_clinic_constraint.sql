-- V13__add_platform_admin_role_and_clinic_constraint.sql

-- 1. Safely drop legacy role check constraints on users table
DO $$
DECLARE
    r RECORD;
BEGIN
    FOR r IN (
        SELECT conname
        FROM pg_constraint con
        JOIN pg_class rel ON rel.oid = con.conrelid
        JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
        WHERE rel.relname IN ('users', 'Users')
          AND con.contype = 'c'
          AND pg_get_constraintdef(con.oid) LIKE '%role%'
    ) LOOP
        EXECUTE 'ALTER TABLE users DROP CONSTRAINT IF EXISTS ' || quote_ident(r.conname);
    END LOOP;
END $$;

-- 2. Add updated role check constraint allowing PLATFORM_ADMIN
ALTER TABLE users ADD CONSTRAINT users_role_check
    CHECK (role IN ('DOCTOR', 'NURSE', 'RECEPTIONIST', 'PLATFORM_ADMIN'));

-- 3. Allow clinic_id to be NULL for platform administrators
ALTER TABLE users ALTER COLUMN clinic_id DROP NOT NULL;

-- 4. Enforce strict mutual exclusion: PLATFORM_ADMIN must have NULL clinic_id, while ordinary clinic users must have NOT NULL clinic_id
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_clinic_check;
ALTER TABLE users ADD CONSTRAINT users_clinic_check
    CHECK (
        (role = 'PLATFORM_ADMIN' AND clinic_id IS NULL)
        OR
        (role <> 'PLATFORM_ADMIN' AND clinic_id IS NOT NULL)
    );
