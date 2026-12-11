-- Allow notifications that flag uncertain online payments for staff reconciliation.
ALTER TABLE notifications
    DROP CONSTRAINT IF EXISTS notifications_type_check;

ALTER TABLE notifications
    ADD CONSTRAINT notifications_type_check CHECK (
        type IN (
            'CLASS_SCHEDULE',
            'CLASS_RESCHEDULED',
            'CLASS_CANCELLED',
            'SUBSCRIPTION_EXPIRING',
            'SUBSCRIPTION_ACTIVATED',
            'SUBSCRIPTION_EXPIRED',
            'PAYMENT_CONFIRMED',
            'PAYMENT_FAILED',
            'PAYMENT_RECONCILIATION_REQUIRED',
            'SUPPORT_REQUEST_CREATED',
            'SUPPORT_REQUEST_UPDATED',
            'GENERAL'
        )
    );

-- Payment reconciliation became a persisted status for uncertain gateway outcomes.
ALTER TABLE payments
    DROP CONSTRAINT IF EXISTS payments_status_check;

ALTER TABLE payments
    ADD CONSTRAINT payments_status_check CHECK (
        status IN ('PENDING', 'RECONCILIATION_REQUIRED', 'PAID', 'FAILED', 'REFUNDED')
    );
