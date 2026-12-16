-- Replace PayOS online gateway with SePay. Apply after V5__remove_vnpay.sql.
-- Open PayOS payments may still settle outside this application, so keep them unresolved for staff review.
BEGIN;

ALTER TABLE payments
    DROP CONSTRAINT IF EXISTS payments_status_check;

ALTER TABLE payments
    ADD CONSTRAINT payments_status_check CHECK (
        status IN ('PENDING', 'RECONCILIATION_REQUIRED', 'PAID', 'FAILED', 'REFUNDED')
    );

UPDATE payments
SET status = CASE WHEN status = 'PENDING' THEN 'RECONCILIATION_REQUIRED' ELSE status END,
    failure_reason = CASE WHEN status = 'PENDING'
        THEN 'Legacy PayOS payment requires manual reconciliation after gateway replacement'
        ELSE failure_reason
    END,
    provider = NULL
WHERE provider = 'PAYOS';

ALTER TABLE payments
    DROP CONSTRAINT IF EXISTS payments_provider_check;

ALTER TABLE payments
    ADD CONSTRAINT payments_provider_check CHECK (
        provider IS NULL OR provider IN ('SEPAY')
    );

INSERT INTO notifications (created_at, recipient_id, type, title, message, is_read)
SELECT CURRENT_TIMESTAMP,
       manager.id,
       'PAYMENT_RECONCILIATION_REQUIRED',
       'Legacy online payment requires reconciliation',
       'Payment ' || payment.id || ' was pending when its gateway was replaced. Verify settlement before closing it.',
       FALSE
FROM payments payment
CROSS JOIN users manager
WHERE payment.failure_reason = 'Legacy PayOS payment requires manual reconciliation after gateway replacement'
  AND manager.role = 'MANAGER'
  AND manager.deleted_at IS NULL
  AND NOT EXISTS (
      SELECT 1
      FROM notifications notification
      WHERE notification.recipient_id = manager.id
        AND notification.type = 'PAYMENT_RECONCILIATION_REQUIRED'
        AND notification.message = 'Payment ' || payment.id
            || ' was pending when its gateway was replaced. Verify settlement before closing it.'
  );

COMMIT;
