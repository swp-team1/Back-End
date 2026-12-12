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
            'PT_BOOKING_CONFIRMED',
            'PT_BOOKING_CANCELLED',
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

-- Invoice PDFs must use the package name captured when the invoice was issued.
ALTER TABLE invoices
    ADD COLUMN IF NOT EXISTS membership_package_name VARCHAR(120);

UPDATE invoices invoice
SET membership_package_name = COALESCE(package.name, 'Membership #' || subscription.id::text)
FROM payments payment
JOIN member_subscriptions subscription ON subscription.id = payment.subscription_id
LEFT JOIN membership_packages package ON package.id = subscription.membership_package_id
WHERE invoice.payment_id = payment.id
  AND invoice.membership_package_name IS NULL;

ALTER TABLE invoices
    ALTER COLUMN membership_package_name SET NOT NULL;
