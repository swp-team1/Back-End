-- ============================================================================
-- SportCore / SportCenterManagementBE - FULL DEMO SEED (ALL BUSINESS SCENARIOS)
-- ============================================================================
-- Timezone: Asia/Ho_Chi_Minh (dynamic relative dates -> always fresh on demo day!)
-- Password for ALL demo accounts: 12345678
-- BCrypt hash verified with Spring Security BCryptPasswordEncoder:
--   $2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36
-- ============================================================================

BEGIN;

\if :{?demo_date}
\else
\set demo_date ''
\endif

-- Store resolved anchor date/time for all sections (uses demo_date if provided, else current VN time)
CREATE TEMP TABLE _seed_anchor AS
SELECT
    COALESCE(
        NULLIF(:'demo_date', '')::date,
        (NOW() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
    ) AS today_vn,
    (NULLIF(:'demo_date', '') IS NOT NULL) AS is_pinned_date,
    (NOW() AT TIME ZONE 'Asia/Ho_Chi_Minh') AS local_now;

-- 1. Clean slate with deterministic IDs
TRUNCATE TABLE
    ai_messages,
    ai_conversations,
    attendance_records,
    training_records,
    training_plan_assignments,
    training_plans,
    pt_bookings,
    coach_availabilities,
    class_bookings,
    class_sessions,
    class_schedule_rules,
    sport_classes,
    rooms,
    disciplines,
    invoices,
    payments,
    member_subscriptions,
    membership_packages,
    support_requests,
    notifications,
    audit_logs,
    email_otp_tokens,
    password_reset_tokens,
    refresh_tokens,
    member_profiles,
    coach_profiles,
    users
RESTART IDENTITY CASCADE;

-- ============================================================================
-- 2. USERS (13 accounts covering every role & edge case; password = 12345678)
-- ============================================================================
INSERT INTO users (id, email, password, full_name, phone, role, account_status, email_verified_at, last_login_at, created_at, updated_at, deleted_at)
VALUES
    -- Staff & Coaches
    (1,  'manager@sportcore.vn',          '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Nguyễn Quản Lý',     '0901000001', 'MANAGER',      'ACTIVE', NOW() - INTERVAL '30 days', NOW() - INTERVAL '1 hour',  NOW() - INTERVAL '30 days', NOW(), NULL),
    (2,  'receptionist@sportcore.vn',     '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Trần Lễ Tân',        '0901000002', 'RECEPTIONIST', 'ACTIVE', NOW() - INTERVAL '30 days', NOW() - INTERVAL '2 hours', NOW() - INTERVAL '30 days', NOW(), NULL),
    (3,  'coach@sportcore.vn',            '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Nguyễn Minh Quân',   '0901000003', 'COACH',        'ACTIVE', NOW() - INTERVAL '30 days', NOW() - INTERVAL '3 hours', NOW() - INTERVAL '30 days', NOW(), NULL),
    (4,  'coach2@sportcore.vn',           '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Trần Bảo Long',      '0901000004', 'COACH',        'ACTIVE', NOW() - INTERVAL '25 days', NOW() - INTERVAL '5 hours', NOW() - INTERVAL '25 days', NOW(), NULL),

    -- Members (all business scenarios)
    (5,  'member@sportcore.vn',           '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Lê Hoàng Nam',       '0902000005', 'MEMBER',       'ACTIVE', NOW() - INTERVAL '20 days', NOW() - INTERVAL '1 hour',  NOW() - INTERVAL '20 days', NOW(), NULL),
    (6,  'member.expiring@sportcore.vn',  '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Phạm Thu Hà',        '0902000006', 'MEMBER',       'ACTIVE', NOW() - INTERVAL '28 days', NOW() - INTERVAL '1 day',   NOW() - INTERVAL '28 days', NOW(), NULL),
    (7,  'member.expired@sportcore.vn',   '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Vũ Quốc Khánh',      '0902000007', 'MEMBER',       'ACTIVE', NOW() - INTERVAL '40 days', NOW() - INTERVAL '6 days',  NOW() - INTERVAL '40 days', NOW(), NULL),
    (8,  'member.nosession@sportcore.vn', '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Đặng Ngọc Linh',     '0902000008', 'MEMBER',       'ACTIVE', NOW() - INTERVAL '18 days', NOW() - INTERVAL '1 day',   NOW() - INTERVAL '18 days', NOW(), NULL),
    (9,  'member.pending@sportcore.vn',   '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Ngô Gia Bảo',        '0902000009', 'MEMBER',       'ACTIVE', NOW() - INTERVAL '5 days',  NOW() - INTERVAL '30 mins', NOW() - INTERVAL '5 days',  NOW(), NULL),
    (10, 'member.reconcile@sportcore.vn', '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Bùi Thanh Tùng',     '0902000010', 'MEMBER',       'ACTIVE', NOW() - INTERVAL '10 days', NOW() - INTERVAL '2 hours', NOW() - INTERVAL '10 days', NOW(), NULL),
    -- Non-@sportcore.vn email so DemoAccountVerificationInitializer keeps it UNVERIFIED for OTP demo!
    (11, 'unverified.member@demo-otp.test','$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Hoàng Mai Anh',     '0902000011', 'MEMBER',       'ACTIVE', NULL,                       NULL,                       NOW() - INTERVAL '1 day',   NOW(), NULL),
    (12, 'member.locked@sportcore.vn',    '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Trương Văn Đức',     '0902000012', 'MEMBER',       'LOCKED', NOW() - INTERVAL '15 days', NOW() - INTERVAL '3 days',  NOW() - INTERVAL '15 days', NOW(), NULL),
    (13, 'member.scheduled@sportcore.vn', '$2a$10$WBFPhSPc5j5vEhP.ZqSYoeT5.yBcH61ofMqbreOGFFyA3yY543t36', 'Lý Mỹ Duyên',        '0902000013', 'MEMBER',       'ACTIVE', NOW() - INTERVAL '27 days', NOW() - INTERVAL '4 hours', NOW() - INTERVAL '27 days', NOW(), NULL);

-- Coach & Member Profiles (used by PT selection & Gemini AI context)
INSERT INTO coach_profiles (id, user_id, specialization, bio, created_at, updated_at)
VALUES
    (1, 3, 'Yoga, Core & PT Fitness 1-1', '8 năm kinh nghiệm huấn luyện cá nhân, phục hồi tư thế và tăng sức bền.', NOW() - INTERVAL '30 days', NOW()),
    (2, 4, 'Boxing, HIIT & Sức mạnh',     'HLV Boxing chuyên nghiệp, chuyên giáo án đốt mỡ và phản xạ tốc độ.',    NOW() - INTERVAL '25 days', NOW());

INSERT INTO member_profiles (id, user_id, fitness_goal, experience_level, created_at, updated_at)
VALUES
    (1, 5, 'Tăng cơ, giảm mỡ bụng và cải thiện sức bền chạy 5km', 'INTERMEDIATE', NOW() - INTERVAL '20 days', NOW()),
    (2, 6, 'Cải thiện độ dẻo dai và giảm đau mỏi vai gáy',         'BEGINNER',     NOW() - INTERVAL '28 days', NOW()),
    (3, 8, 'Tăng sức mạnh phần thân trên và giữ vóc dáng',         'INTERMEDIATE', NOW() - INTERVAL '18 days', NOW());

-- ============================================================================
-- 3. MEMBERSHIP PACKAGES (Group Class, Unlimited, PT 1-1, 2,000 VND SePay Demo, Inactive)
-- ============================================================================
INSERT INTO membership_packages (id, name, description, price, duration_days, session_limit, is_active, package_type, session_duration_minutes, created_at, updated_at, deleted_at)
VALUES
    (1, 'Gói Lớp Nhóm 1 Tháng (15 buổi)',       'Tham gia tất cả lớp nhóm Yoga, Boxing, Pilates, HIIT trong 30 ngày (15 lượt).',     1200000.00, 30, 15,   TRUE,  'GROUP_CLASS',       NULL, NOW() - INTERVAL '30 days', NOW(), NULL),
    (2, 'Gói Lớp Nhóm 3 Tháng (Không giới hạn)','Đặt lớp nhóm không giới hạn số buổi trong 90 ngày, tiết kiệm 15%.',                3200000.00, 90, NULL, TRUE,  'GROUP_CLASS',       NULL, NOW() - INTERVAL '30 days', NOW(), NULL),
    (3, 'Gói PT 1-1 Cơ Bản (10 buổi - 60 phút)','Tập kèm 1-1 cùng mọi HLV PT của trung tâm, mỗi buổi 60 phút, hạn 60 ngày.',        4500000.00, 60, 10,   TRUE,  'PERSONAL_TRAINING', 60,   NOW() - INTERVAL '30 days', NOW(), NULL),
    (4, 'Gói PT 1-1 Chuyên Sâu (20 buổi - 90p)','Giáo án cá nhân hóa chuyên sâu 90 phút/buổi cùng HLV PT, hạn 90 ngày.',            8000000.00, 90, 20,   TRUE,  'PERSONAL_TRAINING', 90,   NOW() - INTERVAL '30 days', NOW(), NULL),
    (5, 'Gói Test SePay 2.000đ (Demo Hội Đồng)','Gói dùng thử 7 ngày (3 buổi) để demo quét QR VietQR SePay tiền thật 2.000đ.',       2000.00,    7,  3,    TRUE,  'GROUP_CLASS',       NULL, NOW() - INTERVAL '10 days', NOW(), NULL),
    (6, 'Gói Cũ Ngừng Bán (2025)',               'Gói đã ngừng kinh doanh để demo trạng thái inactive (Member không nhìn thấy).',      990000.00,  30, 10,   FALSE, 'GROUP_CLASS',       NULL, NOW() - INTERVAL '60 days', NOW(), NULL);

-- ============================================================================
-- 4. MEMBER SUBSCRIPTIONS (Every status: ACTIVE, NEAR-EXPIRY, EXPIRED, 0-SESSIONS,
--    PENDING_PAYMENT, SCHEDULED, GROUP + PT IN PARALLEL, RECONCILIATION-BLOCKED)
-- ============================================================================
INSERT INTO member_subscriptions (
    id, member_id, membership_package_id, status, start_date, end_date,
    remaining_sessions, price_at_purchase, duration_days_at_purchase, session_limit_at_purchase,
    activated_at, package_type_at_purchase, session_duration_minutes_at_purchase,
    created_at, updated_at
)
VALUES
    -- Member #5 (member@sportcore.vn): ACTIVE Group + ACTIVE PT 1-1 in parallel!
    (1,  5,  1, 'ACTIVE',          ((SELECT today_vn FROM _seed_anchor) - 5),  ((SELECT today_vn FROM _seed_anchor) + 24), 10, 1200000.00, 30, 15,   NOW() - INTERVAL '5 days',  'GROUP_CLASS',       NULL, NOW() - INTERVAL '5 days',  NOW()),
    (2,  5,  3, 'ACTIVE',          ((SELECT today_vn FROM _seed_anchor) - 4),  ((SELECT today_vn FROM _seed_anchor) + 55), 6,  4500000.00, 60, 10,   NOW() - INTERVAL '4 days',  'PERSONAL_TRAINING', 60,   NOW() - INTERVAL '4 days',  NOW()),

    -- Member #6 (member.expiring@sportcore.vn): NEAR-EXPIRY Group (expires in +2 days, 2 sessions left -> demo RENEWAL!)
    (3,  6,  1, 'ACTIVE',          ((SELECT today_vn FROM _seed_anchor) - 27), ((SELECT today_vn FROM _seed_anchor) + 2),  2,  1200000.00, 30, 15,   NOW() - INTERVAL '27 days', 'GROUP_CLASS',       NULL, NOW() - INTERVAL '27 days', NOW()),

    -- Member #7 (member.expired@sportcore.vn): EXPIRED Group (-5 days) + EXPIRED PT (-3 days) -> blocked from booking!
    (4,  7,  1, 'EXPIRED',         ((SELECT today_vn FROM _seed_anchor) - 35), ((SELECT today_vn FROM _seed_anchor) - 5),  4,  1200000.00, 30, 15,   NOW() - INTERVAL '35 days', 'GROUP_CLASS',       NULL, NOW() - INTERVAL '35 days', NOW()),
    (5,  7,  3, 'EXPIRED',         ((SELECT today_vn FROM _seed_anchor) - 63), ((SELECT today_vn FROM _seed_anchor) - 3),  3,  4500000.00, 60, 10,   NOW() - INTERVAL '63 days', 'PERSONAL_TRAINING', 60,   NOW() - INTERVAL '63 days', NOW()),

    -- Member #8 (member.nosession@sportcore.vn): ACTIVE by date, but 0 REMAINING SESSIONS (both Group & PT)!
    (6,  8,  1, 'ACTIVE',          ((SELECT today_vn FROM _seed_anchor) - 14), ((SELECT today_vn FROM _seed_anchor) + 15), 0,  1200000.00, 30, 15,   NOW() - INTERVAL '14 days', 'GROUP_CLASS',       NULL, NOW() - INTERVAL '14 days', NOW()),
    (7,  8,  3, 'ACTIVE',          ((SELECT today_vn FROM _seed_anchor) - 10), ((SELECT today_vn FROM _seed_anchor) + 49), 0,  4500000.00, 60, 10,   NOW() - INTERVAL '10 days', 'PERSONAL_TRAINING', 60,   NOW() - INTERVAL '10 days', NOW()),

    -- Member #9 (member.pending@sportcore.vn): PENDING_PAYMENT for 2,000 VND SePay package -> demo cancel/switch OR pay counter OR pay SePay QR!
    (8,  9,  5, 'PENDING_PAYMENT', ((SELECT today_vn FROM _seed_anchor)),      ((SELECT today_vn FROM _seed_anchor) + 6),  3,  2000.00,    7,  3,    NULL,                       'GROUP_CLASS',       NULL, NOW() - INTERVAL '2 mins',  NOW()),

    -- Member #10 (member.reconcile@sportcore.vn): PENDING_PAYMENT blocked by RECONCILIATION_REQUIRED payment!
    (9,  10, 1, 'PENDING_PAYMENT', ((SELECT today_vn FROM _seed_anchor)),      ((SELECT today_vn FROM _seed_anchor) + 29), 15, 1200000.00, 30, 15,   NULL,                       'GROUP_CLASS',       NULL, NOW() - INTERVAL '2 hours', NOW()),

    -- Member #13 (member.scheduled@sportcore.vn): ACTIVE Unlimited (+3 days) + SCHEDULED Renewal (+4..+93 days) + PENDING_PAYMENT PT with EXPIRED payment!
    (10, 13, 2, 'ACTIVE',          ((SELECT today_vn FROM _seed_anchor) - 86), ((SELECT today_vn FROM _seed_anchor) + 3),  NULL, 3200000.00, 90, NULL, NOW() - INTERVAL '86 days', 'GROUP_CLASS',       NULL, NOW() - INTERVAL '86 days', NOW()),
    (11, 13, 1, 'SCHEDULED',       ((SELECT today_vn FROM _seed_anchor) + 4),  ((SELECT today_vn FROM _seed_anchor) + 33), 15,   1200000.00, 30, 15,   NOW() - INTERVAL '1 day',   'GROUP_CLASS',       NULL, NOW() - INTERVAL '1 day',   NOW()),
    (12, 13, 3, 'PENDING_PAYMENT', ((SELECT today_vn FROM _seed_anchor)),      ((SELECT today_vn FROM _seed_anchor) + 59), 10,   4500000.00, 60, 10,   NULL,                       'PERSONAL_TRAINING', 60,   NOW() - INTERVAL '35 mins', NOW());

-- ============================================================================
-- 5. PAYMENTS & INVOICES (Rich spread for Reports + Pending/Expired/Reconcile)
-- ============================================================================
INSERT INTO payments (
    id, subscription_id, amount, method, provider, status,
    transaction_reference, checkout_url, idempotency_key,
    created_by_id, received_by, paid_at, expires_at, cancelled_at, failure_reason,
    created_at, updated_at
)
VALUES
    -- 7 PAID payments spread across recent days & methods (CASH, BANK_TRANSFER, ONLINE/SEPAY)
    (1,  1,  1200000.00, 'ONLINE',        'SEPAY', 'PAID',                    'FT2635000001', NULL, 'demo-pay-01', 5,  NULL, NOW() - INTERVAL '5 days',  NULL,                       NULL,                       NULL,                                                                          NOW() - INTERVAL '5 days',  NOW() - INTERVAL '5 days'),
    (2,  2,  4500000.00, 'BANK_TRANSFER', NULL,    'PAID',                    NULL,           NULL, 'demo-pay-02', 2,  2,    NOW() - INTERVAL '4 days',  NULL,                       NULL,                       NULL,                                                                          NOW() - INTERVAL '4 days',  NOW() - INTERVAL '4 days'),
    (3,  3,  1200000.00, 'CASH',          NULL,    'PAID',                    NULL,           NULL, 'demo-pay-03', 2,  2,    NOW() - INTERVAL '27 days', NULL,                       NULL,                       NULL,                                                                          NOW() - INTERVAL '27 days', NOW() - INTERVAL '27 days'),
    (4,  6,  1200000.00, 'ONLINE',        'SEPAY', 'PAID',                    'FT2635000004', NULL, 'demo-pay-04', 8,  NULL, NOW() - INTERVAL '14 days', NULL,                       NULL,                       NULL,                                                                          NOW() - INTERVAL '14 days', NOW() - INTERVAL '14 days'),
    (5,  7,  4500000.00, 'CASH',          NULL,    'PAID',                    NULL,           NULL, 'demo-pay-05', 2,  2,    NOW() - INTERVAL '10 days', NULL,                       NULL,                       NULL,                                                                          NOW() - INTERVAL '10 days', NOW() - INTERVAL '10 days'),
    (6,  10, 3200000.00, 'BANK_TRANSFER', NULL,    'PAID',                    NULL,           NULL, 'demo-pay-06', 2,  2,    NOW() - INTERVAL '12 days', NULL,                       NULL,                       NULL,                                                                          NOW() - INTERVAL '12 days', NOW() - INTERVAL '12 days'),
    (7,  11, 1200000.00, 'ONLINE',        'SEPAY', 'PAID',                    'FT2635000007', NULL, 'demo-pay-07', 13, NULL, NOW() - INTERVAL '1 day',   NULL,                       NULL,                       NULL,                                                                          NOW() - INTERVAL '1 day',   NOW() - INTERVAL '1 day'),

    -- Payment #8: PENDING SePay (2,000 VND) for Member #9 (Sub #8) -> live SePay OR cancel/switch demo!
    (8,  8,  2000.00,    'ONLINE',        'SEPAY', 'PENDING',                 'DH8', 'https://qr.sepay.vn/img?acc=962470944678917&bank=BIDV&amount=2000&des=DH8&template=compact', 'demo-pay-08', 9,  NULL, NULL,
     CASE WHEN (SELECT is_pinned_date FROM _seed_anchor)
          THEN (((SELECT today_vn FROM _seed_anchor)::timestamp + TIME '23:59:59') AT TIME ZONE 'Asia/Ho_Chi_Minh')
          ELSE NOW() + INTERVAL '15 mins'
     END, NULL, NULL, NOW() - INTERVAL '1 min', NOW()),

    -- Payment #9: RECONCILIATION_REQUIRED for Member #10 (Sub #9) -> blocks new checkout, offline payment & sub cancel!
    (9,  9,  1200000.00, 'ONLINE',        'SEPAY', 'RECONCILIATION_REQUIRED', 'FT-LATE-0009', NULL, 'demo-pay-09', 10, NULL, NULL, NOW() - INTERVAL '1 hour',  NOW() - INTERVAL '90 mins', 'Cancelled | Late SePay confirmation received; refund required',                NOW() - INTERVAL '2 hours', NOW() - INTERVAL '50 mins'),

    -- Payment #10: Already-EXPIRED PENDING SePay payment (expires_at = NOW() - 20 min) for Member #13 (Sub #12)
    -- -> demo expire-pending endpoint OR direct webhook expiresAt protection!
    (10, 12, 4500000.00, 'ONLINE',        'SEPAY', 'PENDING',                 'DH10', 'https://qr.sepay.vn/img?acc=962470944678917&bank=BIDV&amount=4500000&des=DH10&template=compact', 'demo-pay-10', 13, NULL, NULL, NOW() - INTERVAL '20 mins', NULL, NULL, NOW() - INTERVAL '35 mins', NOW() - INTERVAL '35 mins');

INSERT INTO invoices (id, payment_id, invoice_number, membership_package_name, total_amount, issued_at, created_at)
VALUES
    (1, 1, 'INV-000000000001', 'Gói Lớp Nhóm 1 Tháng (15 buổi)',        1200000.00, NOW() - INTERVAL '5 days',  NOW() - INTERVAL '5 days'),
    (2, 2, 'INV-000000000002', 'Gói PT 1-1 Cơ Bản (10 buổi - 60 phút)', 4500000.00, NOW() - INTERVAL '4 days',  NOW() - INTERVAL '4 days'),
    (3, 3, 'INV-000000000003', 'Gói Lớp Nhóm 1 Tháng (15 buổi)',        1200000.00, NOW() - INTERVAL '27 days', NOW() - INTERVAL '27 days'),
    (4, 4, 'INV-000000000004', 'Gói Lớp Nhóm 1 Tháng (15 buổi)',        1200000.00, NOW() - INTERVAL '14 days', NOW() - INTERVAL '14 days'),
    (5, 5, 'INV-000000000005', 'Gói PT 1-1 Cơ Bản (10 buổi - 60 phút)', 4500000.00, NOW() - INTERVAL '10 days', NOW() - INTERVAL '10 days'),
    (6, 6, 'INV-000000000006', 'Gói Lớp Nhóm 3 Tháng (Không giới hạn)', 3200000.00, NOW() - INTERVAL '12 days', NOW() - INTERVAL '12 days'),
    (7, 7, 'INV-000000000007', 'Gói Lớp Nhóm 1 Tháng (15 buổi)',        1200000.00, NOW() - INTERVAL '1 day',   NOW() - INTERVAL '1 day');

-- ============================================================================
-- 6. FACILITIES: DISCIPLINES, ROOMS, SPORT CLASSES, CLASS SESSIONS
-- ============================================================================
INSERT INTO disciplines (id, name, description, is_active, created_at, updated_at, deleted_at)
VALUES
    (1, 'Yoga',    'Cân bằng cơ thể, kéo giãn và điều hòa hơi thở.', TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (2, 'Boxing',  'Đấm bốc tăng sức bền tim mạch và phản xạ.',      TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (3, 'Pilates', 'Tăng cường cơ lõi (core) và độ linh hoạt.',      TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (4, 'HIIT',    'Tập cường độ cao ngắt quãng giúp đốt mỡ nhanh.', TRUE, NOW() - INTERVAL '30 days', NOW(), NULL);

INSERT INTO rooms (id, name, description, capacity, is_active, created_at, updated_at, deleted_at)
VALUES
    (1, 'Phòng Yoga A1',    'Sàn gỗ chống trượt, thảm tập và ánh sáng tự nhiên (dùng demo chặn giảm sức chứa < 10).', 15, TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (2, 'Sàn Boxing B1',    'Bao cát chuyên dụng, găng tập và sàn đệm tiêu chuẩn.',                                   12, TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (3, 'Studio Pilates C1','Phòng tập nhóm nhỏ tối đa 2 học viên (dùng demo lớp ĐÃ ĐẦY 2/2).',                        2,  TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (4, 'Phòng HIIT D1',    'Khu tập chức năng với tạ chuông, dây thừng và máy chạy.',                                20, TRUE, NOW() - INTERVAL '30 days', NOW(), NULL);

INSERT INTO sport_classes (id, name, description, discipline_id, max_capacity, is_active, created_at, updated_at, deleted_at)
VALUES
    (1, 'Yoga Sáng Năng Lượng',  'Yoga cơ bản đến trung cấp phù hợp mọi hội viên.',         1, 10, TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (2, 'Boxing Đốt Mỡ Tối',     'Kỹ thuật đấm cơ bản kết hợp cardio tốc độ cao.',          2, 10, TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (3, 'Pilates Nhóm Nhỏ VIP',  'Lớp nhóm nhỏ 2 học viên kèm sát kỹ thuật từng động tác.', 3, 2,  TRUE, NOW() - INTERVAL '30 days', NOW(), NULL),
    (4, 'HIIT Toàn Thân 45p',    'Đốt cháy calo tối đa với tổ hợp bài tập toàn thân.',      4, 15, TRUE, NOW() - INTERVAL '30 days', NOW(), NULL);

-- Dynamic < 12h slot helper: uses 15:00-16:00 on pinned demo date (ideal for Sunday morning demo), or +3h from current VN hour
WITH slots AS (
    SELECT
        today_vn,
        CASE
            WHEN is_pinned_date THEN today_vn
            WHEN EXTRACT(HOUR FROM local_now) <= 18 THEN local_now::date
            ELSE (local_now::date + 1)
        END AS soon_date,
        CASE
            WHEN is_pinned_date THEN TIME '15:00:00'
            WHEN EXTRACT(HOUR FROM local_now) <= 18 THEN make_time((EXTRACT(HOUR FROM local_now)::int + 3), 0, 0)
            ELSE TIME '06:00:00'
        END AS soon_start,
        CASE
            WHEN is_pinned_date THEN TIME '16:00:00'
            WHEN EXTRACT(HOUR FROM local_now) <= 18 THEN make_time((EXTRACT(HOUR FROM local_now)::int + 4), 0, 0)
            ELSE TIME '07:00:00'
        END AS soon_end
    FROM _seed_anchor
)
INSERT INTO class_sessions (
    id, sport_class_id, schedule_rule_id, coach_id, substitute_coach_id, room_id,
    session_date, start_time, end_time, capacity, current_bookings, status,
    created_at, updated_at, deleted_at
)
SELECT * FROM (
    -- #1: Past COMPLETED (-4 days)
    SELECT 1, 1, NULL::bigint, 3, NULL::bigint, 1, (today_vn - 4), TIME '08:00:00', TIME '09:00:00', 10, 3, 'COMPLETED', NOW() - INTERVAL '10 days', NOW(), NULL::timestamptz FROM slots
    UNION ALL
    -- #2: Past COMPLETED (-2 days)
    SELECT 2, 2, NULL::bigint, 4, NULL::bigint, 2, (today_vn - 2), TIME '18:00:00', TIME '19:00:00', 10, 2, 'COMPLETED', NOW() - INTERVAL '8 days',  NOW(), NULL FROM slots
    UNION ALL
    -- #3: TODAY session (FR-26 Coach roster + Attendance check-in + Training Record demo)
    SELECT 3, 1, NULL::bigint, 3, NULL::bigint, 1, today_vn,       TIME '09:00:00', TIME '10:00:00', 10, 3, 'SCHEDULED', NOW() - INTERVAL '5 days',  NOW(), NULL FROM slots
    UNION ALL
    -- #4: SOON session (< 12h away) -> member@sportcore.vn booked -> BR07 BLOCKS cancel!
    SELECT 4, 2, NULL::bigint, 4, NULL::bigint, 2, soon_date,      soon_start,      soon_end,        10, 1, 'SCHEDULED', NOW() - INTERVAL '3 days',  NOW(), NULL FROM slots
    UNION ALL
    -- #5: UPCOMING > 12h (+2 days, 09:00-10:00) -> member@sportcore.vn booked -> CAN cancel & refund!
    SELECT 5, 1, NULL::bigint, 3, NULL::bigint, 1, (today_vn + 2), TIME '09:00:00', TIME '10:00:00', 10, 1, 'SCHEDULED', NOW() - INTERVAL '3 days',  NOW(), NULL FROM slots
    UNION ALL
    -- #6: UPCOMING > 12h OPEN (+2 days, 17:00-18:00, Room A1, capacity 10) -> Member books live + blocks Room A1 capacity < 10!
    SELECT 6, 1, NULL::bigint, 3, NULL::bigint, 1, (today_vn + 2), TIME '17:00:00', TIME '18:00:00', 10, 0, 'SCHEDULED', NOW() - INTERVAL '2 days',  NOW(), NULL FROM slots
    UNION ALL
    -- #7: UPCOMING > 12h FULL (+3 days, 10:00-11:00, Studio Pilates C1, capacity 2/2) -> blocks new booking!
    SELECT 7, 3, NULL::bigint, 3, NULL::bigint, 3, (today_vn + 3), TIME '10:00:00', TIME '11:00:00', 2,  2, 'SCHEDULED', NOW() - INTERVAL '2 days',  NOW(), NULL FROM slots
    UNION ALL
    -- #8: UPCOMING > 12h OPEN HIIT (+3 days, 18:00-19:00, Room D1, capacity 15) -> Receptionist books on behalf of Member!
    SELECT 8, 4, NULL::bigint, 4, NULL::bigint, 4, (today_vn + 3), TIME '18:00:00', TIME '19:00:00', 15, 0, 'SCHEDULED', NOW() - INTERVAL '2 days',  NOW(), NULL FROM slots
    UNION ALL
    -- #9: UPCOMING (+5 days, 18:00-19:00, Room D1, capacity 15) -> member.scheduled@sportcore.vn books with SCHEDULED Sub #11!
    SELECT 9, 4, NULL::bigint, 4, NULL::bigint, 4, (today_vn + 5), TIME '18:00:00', TIME '19:00:00', 15, 0, 'SCHEDULED', NOW() - INTERVAL '2 days',  NOW(), NULL FROM slots
) s;

-- ============================================================================
-- 7. CLASS BOOKINGS & ATTENDANCE RECORDS
-- ============================================================================
INSERT INTO class_bookings (
    id, class_session_id, member_id, subscription_id, created_by_id, cancelled_by_id,
    status, booked_at, cancelled_at, cancellation_reason, credit_status,
    created_at, updated_at, deleted_at
)
VALUES
    -- Past session #1 bookings (3 students)
    (1, 1, 5,  1,  5,  NULL, 'CONFIRMED', NOW() - INTERVAL '6 days', NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '6 days', NOW(), NULL),
    (2, 1, 6,  3,  6,  NULL, 'CONFIRMED', NOW() - INTERVAL '6 days', NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '6 days', NOW(), NULL),
    (3, 1, 13, 10, 13, NULL, 'CONFIRMED', NOW() - INTERVAL '6 days', NULL, NULL, 'NOT_APPLICABLE', NOW() - INTERVAL '6 days', NOW(), NULL),

    -- Past session #2 bookings (2 students)
    (4, 2, 5,  1,  5,  NULL, 'CONFIRMED', NOW() - INTERVAL '4 days', NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '4 days', NOW(), NULL),
    (5, 2, 8,  6,  8,  NULL, 'CONFIRMED', NOW() - INTERVAL '4 days', NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '4 days', NOW(), NULL),

    -- TODAY session #3 bookings (3 students -> Coach #3 sees them via FR-26 & checks attendance!)
    (6, 3, 5,  1,  5,  NULL, 'CONFIRMED', NOW() - INTERVAL '2 days', NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '2 days', NOW(), NULL),
    (7, 3, 6,  3,  6,  NULL, 'CONFIRMED', NOW() - INTERVAL '2 days', NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '2 days', NOW(), NULL),
    (8, 3, 13, 10, 13, NULL, 'CONFIRMED', NOW() - INTERVAL '2 days', NULL, NULL, 'NOT_APPLICABLE', NOW() - INTERVAL '2 days', NOW(), NULL),

    -- SOON (<12h) session #4 booking -> member@sportcore.vn CANNOT cancel (BR07)!
    (9, 4, 5,  1,  5,  NULL, 'CONFIRMED', NOW() - INTERVAL '2 days', NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '2 days', NOW(), NULL),

    -- UPCOMING (>12h) session #5 booking -> member@sportcore.vn CAN cancel & get session refunded!
    (10, 5, 5, 1,  5,  NULL, 'CONFIRMED', NOW() - INTERVAL '1 day',  NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '1 day',  NOW(), NULL),

    -- FULL session #7 (2/2 booked by Member #6 and Member #13) -> blocks Member #5 from booking!
    (11, 7, 6,  3,  6,  NULL, 'CONFIRMED', NOW() - INTERVAL '1 day', NULL, NULL, 'DEDUCTED',       NOW() - INTERVAL '1 day',  NOW(), NULL),
    (12, 7, 13, 10, 13, NULL, 'CONFIRMED', NOW() - INTERVAL '1 day', NULL, NULL, 'NOT_APPLICABLE', NOW() - INTERVAL '1 day',  NOW(), NULL);

INSERT INTO attendance_records (id, class_session_id, member_id, marked_by, attendance_status, checked_at, created_at)
VALUES
    (1, 1, 5,  3, 'PRESENT', NOW() - INTERVAL '4 days', NOW() - INTERVAL '4 days'),
    (2, 1, 6,  3, 'PRESENT', NOW() - INTERVAL '4 days', NOW() - INTERVAL '4 days'),
    (3, 1, 13, 3, 'ABSENT',  NOW() - INTERVAL '4 days', NOW() - INTERVAL '4 days'),
    (4, 2, 5,  4, 'PRESENT', NOW() - INTERVAL '2 days', NOW() - INTERVAL '2 days'),
    (5, 2, 8,  4, 'PRESENT', NOW() - INTERVAL '2 days', NOW() - INTERVAL '2 days');

-- ============================================================================
-- 8. PERSONAL TRAINING 1-1: COACH AVAILABILITIES & PT BOOKINGS
-- ============================================================================
WITH slots AS (
    SELECT today_vn FROM _seed_anchor
)
INSERT INTO coach_availabilities (id, coach_id, available_date, start_time, end_time, created_at, updated_at, deleted_at)
SELECT * FROM (
    -- Coach #3 (Nguyễn Minh Quân) available today (wide window), +1, +2, +3 days
    SELECT 1, 3, today_vn,       TIME '07:00:00', TIME '23:30:00', NOW() - INTERVAL '5 days', NOW(), NULL::timestamptz FROM slots
    UNION ALL
    SELECT 2, 3, (today_vn + 1), TIME '07:00:00', TIME '12:00:00', NOW() - INTERVAL '5 days', NOW(), NULL FROM slots
    UNION ALL
    SELECT 3, 3, (today_vn + 1), TIME '14:00:00', TIME '19:00:00', NOW() - INTERVAL '5 days', NOW(), NULL FROM slots
    UNION ALL
    SELECT 4, 3, (today_vn + 2), TIME '13:00:00', TIME '16:30:00', NOW() - INTERVAL '5 days', NOW(), NULL FROM slots
    UNION ALL
    SELECT 5, 3, (today_vn + 3), TIME '13:00:00', TIME '18:00:00', NOW() - INTERVAL '5 days', NOW(), NULL FROM slots
    UNION ALL
    -- Coach #4 (Trần Bảo Long) available today (06:00-20:00 so 06:30 PT session is valid), +2, +3 days
    SELECT 6, 4, today_vn,       TIME '06:00:00', TIME '20:00:00', NOW() - INTERVAL '5 days', NOW(), NULL FROM slots
    UNION ALL
    SELECT 7, 4, (today_vn + 2), TIME '09:00:00', TIME '12:00:00', NOW() - INTERVAL '5 days', NOW(), NULL FROM slots
    UNION ALL
    SELECT 8, 4, (today_vn + 2), TIME '14:00:00', TIME '18:00:00', NOW() - INTERVAL '5 days', NOW(), NULL FROM slots
    UNION ALL
    SELECT 9, 4, (today_vn + 3), TIME '09:00:00', TIME '12:00:00', NOW() - INTERVAL '5 days', NOW(), NULL FROM slots
) a;

WITH slots AS (
    SELECT
        today_vn,
        CASE
            WHEN is_pinned_date THEN today_vn
            WHEN EXTRACT(HOUR FROM local_now) <= 19 THEN local_now::date
            ELSE (local_now::date + 1)
        END AS pt_soon_date,
        CASE
            WHEN is_pinned_date THEN TIME '16:00:00'
            WHEN EXTRACT(HOUR FROM local_now) = 5  THEN TIME '10:00:00'
            WHEN EXTRACT(HOUR FROM local_now) <= 18 THEN make_time((EXTRACT(HOUR FROM local_now)::int + 4), 0, 0)
            WHEN EXTRACT(HOUR FROM local_now) = 19 THEN TIME '22:00:00'
            ELSE TIME '07:00:00'
        END AS pt_soon_start,
        CASE
            WHEN is_pinned_date THEN TIME '17:00:00'
            WHEN EXTRACT(HOUR FROM local_now) = 5  THEN TIME '11:00:00'
            WHEN EXTRACT(HOUR FROM local_now) <= 18 THEN make_time((EXTRACT(HOUR FROM local_now)::int + 5), 0, 0)
            WHEN EXTRACT(HOUR FROM local_now) = 19 THEN TIME '23:00:00'
            ELSE TIME '08:00:00'
        END AS pt_soon_end
    FROM _seed_anchor
)
INSERT INTO pt_bookings (
    id, member_id, coach_id, subscription_id, created_by_id, cancelled_by_id,
    booking_date, start_time, end_time, status, credit_status,
    booked_at, completed_at, cancelled_at, cancellation_reason, notes,
    created_at, updated_at
)
SELECT * FROM (
    -- #1: Past COMPLETED PT booking (-2 days)
    SELECT 1, 5, 3, 2, 5, NULL::bigint, (today_vn - 2), TIME '15:00:00', TIME '16:00:00', 'COMPLETED', 'DEDUCTED', NOW() - INTERVAL '4 days', NOW() - INTERVAL '2 days', NULL::timestamptz, NULL::varchar, 'Tập cơ lưng và đánh giá chỉ số InBody.', NOW() - INTERVAL '4 days', NOW() FROM slots
    UNION ALL
    -- #2: TODAY early-morning PT booking (06:30-07:30) with Coach #4 -> ALWAYS started so Coach #4 can mark COMPLETED or NO_SHOW even at 8AM demo!
    SELECT 2, 5, 4, 2, 5, NULL::bigint, today_vn,       TIME '06:30:00', TIME '07:30:00', 'CONFIRMED', 'DEDUCTED', NOW() - INTERVAL '2 days', NULL::timestamptz,         NULL::timestamptz, NULL::varchar, 'Buổi PT hôm nay - dùng để HLV đánh dấu Hoàn thành hoặc Vắng mặt.', NOW() - INTERVAL '2 days', NOW() FROM slots
    UNION ALL
    -- #3: SOON (< 12h) PT booking with Coach #3 -> Member/Receptionist BLOCKED from cancelling, Coach/Manager CAN cancel & refund!
    SELECT 3, 5, 3, 2, 5, NULL::bigint, pt_soon_date,   pt_soon_start,   pt_soon_end,     'CONFIRMED', 'DEDUCTED', NOW() - INTERVAL '2 days', NULL::timestamptz,         NULL::timestamptz, NULL::varchar, 'Buổi PT cận giờ (<12h) - demo chặn Member hủy nhưng HLV/Manager hủy hoàn lượt.', NOW() - INTERVAL '2 days', NOW() FROM slots
    UNION ALL
    -- #4: UPCOMING (> 12h, +2 days 14:00-15:00) PT booking with Coach #3 -> Member/Receptionist CAN cancel & get refunded!
    SELECT 4, 5, 3, 2, 5, NULL::bigint, (today_vn + 2), TIME '14:00:00', TIME '15:00:00', 'CONFIRMED', 'DEDUCTED', NOW() - INTERVAL '1 day',  NULL::timestamptz,         NULL::timestamptz, NULL::varchar, 'Buổi PT >12h - demo Member/Lễ tân hủy hoàn 1 lượt.', NOW() - INTERVAL '1 day', NOW() FROM slots
) b;

-- ============================================================================
-- 9. TRAINING PLANS, ASSIGNMENTS & RECORDS (Feeds Coach/Member UI & AI Context)
-- ============================================================================
INSERT INTO training_plans (id, coach_id, created_by, member_id, sport_class_id, title, description, goal, start_date, end_date, status, created_at, updated_at, deleted_at)
VALUES
    (1, 3, 3, 5, NULL, 'Giáo án Tăng cơ & Sức bền 4 tuần', 'Kết hợp Yoga phục hồi, tập core và chạy biến tốc 3 buổi/tuần.', 'Giảm 2kg mỡ, hoàn thành 5km dưới 28 phút', ((SELECT today_vn FROM _seed_anchor) - 7), ((SELECT today_vn FROM _seed_anchor) + 21), 'ACTIVE', NOW() - INTERVAL '7 days', NOW(), NULL);

INSERT INTO training_plan_assignments (id, training_plan_id, member_id, title, description, due_date, status, completed_at, created_at, updated_at)
VALUES
    (1, 1, 5, 'Tuần 1: Plank 3x60s + Squat 4x15', 'Giữ lưng thẳng, nghỉ 60 giây giữa mỗi hiệp.', ((SELECT today_vn FROM _seed_anchor) - 1), 'COMPLETED',   NOW() - INTERVAL '1 day', NOW() - INTERVAL '7 days', NOW()),
    (2, 1, 5, 'Tuần 2: Chạy bộ 3km + Giãn cơ',  'Nhịp tim vùng 2, khởi động kỹ cổ chân.',       ((SELECT today_vn FROM _seed_anchor) + 3), 'IN_PROGRESS', NULL,                     NOW() - INTERVAL '2 days', NOW());

INSERT INTO training_records (id, training_plan_id, member_id, coach_id, class_session_id, result, coach_comment, progress_note, created_at, updated_at)
VALUES
    (1, 1, 5, 3, 1, 'Hoàn thành 100% chuỗi Yoga + Plank 75 giây', 'Tư thế lưng thẳng tốt, cần thả lỏng vai khi hít vào.', 'Tăng thời gian giữ plank từ 45s lên 75s sau 1 tuần.', NOW() - INTERVAL '4 days', NOW() - INTERVAL '4 days');

-- ============================================================================
-- 10. SUPPORT REQUESTS (All 4 BR30 states: OPEN, IN_PROGRESS, RESOLVED, CLOSED)
-- ============================================================================
INSERT INTO support_requests (id, member_id, created_by_id, handled_by, subject, description, category, priority, status, resolution, created_at, updated_at, deleted_at)
VALUES
    (1, 5,  5,  NULL, 'Yêu cầu xuất hóa đơn VAT cho gói PT',      'Nhờ trung tâm hỗ trợ xuất hóa đơn đỏ công ty cho giao dịch gói PT 1-1.',      'BILLING',    'HIGH',   'OPEN',        NULL,                                                   NOW() - INTERVAL '6 hours', NOW(), NULL),
    (2, 6,  6,  2,    'Hỏi thủ tục gia hạn gói sắp hết hạn',      'Gói của tôi còn 2 ngày nữa hết hạn, muốn gia hạn nối tiếp ngay.',            'MEMBERSHIP', 'MEDIUM', 'IN_PROGRESS', NULL,                                                   NOW() - INTERVAL '1 day',   NOW(), NULL),
    (3, 7,  7,  2,    'Đề xuất mở thêm lớp Yoga buổi trưa',       'Mong trung tâm có thêm khung giờ 12:00 cho dân văn phòng.',                  'SCHEDULE',   'LOW',    'RESOLVED',    'Đã ghi nhận và chuyển Quản lý xem xét lịch tháng tới.', NOW() - INTERVAL '3 days',  NOW(), NULL),
    (4, 13, 13, 1,    'Báo hỏng khóa tủ đồ số 14',                'Tủ đồ khu nữ số 14 bị kẹt khóa.',                                            'FACILITY',   'LOW',    'CLOSED',      'Bộ phận kỹ thuật đã thay ổ khóa mới.',                  NOW() - INTERVAL '5 days',  NOW(), NULL);

-- ============================================================================
-- 11. NOTIFICATIONS, AUDIT LOGS & SAMPLE AI CONVERSATION
-- ============================================================================
INSERT INTO notifications (id, recipient_id, type, title, message, is_read, read_at, created_at)
VALUES
    (1, 5,  'PAYMENT_CONFIRMED',               'Thanh toán thành công',             'Giao dịch #1 đã được xác nhận và gói tập của bạn đã kích hoạt.',                       FALSE, NULL, NOW() - INTERVAL '5 days'),
    (2, 6,  'SUBSCRIPTION_EXPIRING',           'Gói tập sắp hết hạn',               'Gói Lớp Nhóm 1 Tháng của bạn sẽ hết hạn sau 2 ngày. Hãy gia hạn sớm để không gián đoạn.', FALSE, NULL, NOW() - INTERVAL '4 hours'),
    (3, 7,  'SUBSCRIPTION_EXPIRED',            'Gói tập đã hết hạn',                'Gói Lớp Nhóm 1 Tháng của bạn đã hết hạn. Vui lòng mua hoặc gia hạn gói mới.',           FALSE, NULL, NOW() - INTERVAL '5 days'),
    (4, 1,  'PAYMENT_RECONCILIATION_REQUIRED', 'Giao dịch SePay cần đối soát',      'Giao dịch #9 của hội viên Bùi Thanh Tùng nhận tiền muộn sau khi hủy, cần kiểm tra hoàn tiền.', FALSE, NULL, NOW() - INTERVAL '50 mins'),
    (5, 10, 'PAYMENT_FAILED',                  'Nhận tiền chuyển khoản muộn',       'Hệ thống nhận được tiền chuyển khoản muộn cho giao dịch #9. Trung tâm sẽ đối soát và hỗ trợ.', FALSE, NULL, NOW() - INTERVAL '50 mins');

INSERT INTO audit_logs (id, actor_id, action, entity_type, entity_id, old_data, new_data, created_at)
VALUES
    (1, 1, 'USER_CREATED',           'User',    2, NULL,                                   '{"role":"RECEPTIONIST","accountStatus":"ACTIVE"}'::jsonb,                          NOW() - INTERVAL '30 days'),
    (2, 2, 'RECORD_OFFLINE_PAYMENT', 'Payment', 2, '{"status":"PENDING"}'::jsonb,          '{"status":"PAID","paymentMethod":"BANK_TRANSFER","amount":"4500000.00"}'::jsonb,   NOW() - INTERVAL '4 days'),
    (3, 2, 'RECORD_OFFLINE_PAYMENT', 'Payment', 5, '{"status":"PENDING"}'::jsonb,          '{"status":"PAID","paymentMethod":"CASH","amount":"4500000.00"}'::jsonb,            NOW() - INTERVAL '10 days'),
    (4, 1, 'STATUS_CHANGE',          'User',    12,'{"accountStatus":"ACTIVE"}'::jsonb,    '{"accountStatus":"LOCKED"}'::jsonb,                                                NOW() - INTERVAL '2 days');

INSERT INTO ai_conversations (id, member_id, type, title, created_at, updated_at)
VALUES
    (1, 5, 'ASSISTANT', 'Lịch khởi động trước khi chạy 5km', NOW() - INTERVAL '1 day', NOW() - INTERVAL '1 day');

INSERT INTO ai_messages (id, conversation_id, sender_type, content, created_at)
VALUES
    (1, 1, 'USER',      'Gợi ý giúp tôi bài khởi động 5 phút trước khi chạy bộ.', NOW() - INTERVAL '1 day'),
    (2, 1, 'ASSISTANT', 'Bạn có thể khởi động 5 phút gồm: xoay khớp cổ chân/gối/hông (2 phút), nâng cao đùi tại chỗ nhẹ (1.5 phút) và ép dẻo động chân sau (1.5 phút). Lưu ý dừng tập nếu thấy đau nhói.', NOW() - INTERVAL '1 day');

-- ============================================================================
-- 12. SYNC ALL POSTGRES SEQUENCES SO LIVE DEMO INSERTS NEVER COLLIDE
-- ============================================================================
SELECT setval(pg_get_serial_sequence('users', 'id'),                     COALESCE((SELECT MAX(id) FROM users), 1), true);
SELECT setval(pg_get_serial_sequence('coach_profiles', 'id'),            COALESCE((SELECT MAX(id) FROM coach_profiles), 1), true);
SELECT setval(pg_get_serial_sequence('member_profiles', 'id'),           COALESCE((SELECT MAX(id) FROM member_profiles), 1), true);
SELECT setval(pg_get_serial_sequence('membership_packages', 'id'),       COALESCE((SELECT MAX(id) FROM membership_packages), 1), true);
SELECT setval(pg_get_serial_sequence('member_subscriptions', 'id'),      COALESCE((SELECT MAX(id) FROM member_subscriptions), 1), true);
SELECT setval(pg_get_serial_sequence('payments', 'id'),                  COALESCE((SELECT MAX(id) FROM payments), 1), true);
SELECT setval(pg_get_serial_sequence('invoices', 'id'),                  COALESCE((SELECT MAX(id) FROM invoices), 1), true);
SELECT setval(pg_get_serial_sequence('disciplines', 'id'),               COALESCE((SELECT MAX(id) FROM disciplines), 1), true);
SELECT setval(pg_get_serial_sequence('rooms', 'id'),                     COALESCE((SELECT MAX(id) FROM rooms), 1), true);
SELECT setval(pg_get_serial_sequence('sport_classes', 'id'),             COALESCE((SELECT MAX(id) FROM sport_classes), 1), true);
SELECT setval(pg_get_serial_sequence('class_sessions', 'id'),            COALESCE((SELECT MAX(id) FROM class_sessions), 1), true);
SELECT setval(pg_get_serial_sequence('class_bookings', 'id'),            COALESCE((SELECT MAX(id) FROM class_bookings), 1), true);
SELECT setval(pg_get_serial_sequence('attendance_records', 'id'),        COALESCE((SELECT MAX(id) FROM attendance_records), 1), true);
SELECT setval(pg_get_serial_sequence('coach_availabilities', 'id'),      COALESCE((SELECT MAX(id) FROM coach_availabilities), 1), true);
SELECT setval(pg_get_serial_sequence('pt_bookings', 'id'),               COALESCE((SELECT MAX(id) FROM pt_bookings), 1), true);
SELECT setval(pg_get_serial_sequence('training_plans', 'id'),            COALESCE((SELECT MAX(id) FROM training_plans), 1), true);
SELECT setval(pg_get_serial_sequence('training_plan_assignments', 'id'), COALESCE((SELECT MAX(id) FROM training_plan_assignments), 1), true);
SELECT setval(pg_get_serial_sequence('training_records', 'id'),          COALESCE((SELECT MAX(id) FROM training_records), 1), true);
SELECT setval(pg_get_serial_sequence('support_requests', 'id'),          COALESCE((SELECT MAX(id) FROM support_requests), 1), true);
SELECT setval(pg_get_serial_sequence('notifications', 'id'),             COALESCE((SELECT MAX(id) FROM notifications), 1), true);
SELECT setval(pg_get_serial_sequence('audit_logs', 'id'),                COALESCE((SELECT MAX(id) FROM audit_logs), 1), true);
SELECT setval(pg_get_serial_sequence('ai_conversations', 'id'),          COALESCE((SELECT MAX(id) FROM ai_conversations), 1), true);
SELECT setval(pg_get_serial_sequence('ai_messages', 'id'),               COALESCE((SELECT MAX(id) FROM ai_messages), 1), true);

COMMIT;
