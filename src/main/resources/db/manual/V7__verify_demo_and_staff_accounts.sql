-- Backfill email_verified_at for existing staff and demo accounts so they can log in
-- after enforcing email OTP verification on login for self-registered members.
UPDATE users
SET email_verified_at = COALESCE(email_verified_at, created_at, NOW())
WHERE email_verified_at IS NULL
  AND deleted_at IS NULL
  AND (
    role IN ('MANAGER', 'RECEPTIONIST', 'COACH')
    OR LOWER(email) LIKE '%@sportcore.vn'
  );
