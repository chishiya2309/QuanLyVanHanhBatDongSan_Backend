-- UC92: Global platform settings management
CREATE TABLE IF NOT EXISTS platform_settings (
    setting_key VARCHAR(120) PRIMARY KEY,
    setting_value TEXT NOT NULL,
    default_value TEXT NOT NULL,
    setting_type VARCHAR(20) NOT NULL CHECK (setting_type IN ('STRING', 'INTEGER', 'BOOLEAN', 'JSON')),
    description TEXT,
    updated_by_account_id UUID REFERENCES accounts(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO platform_settings (setting_key, setting_value, default_value, setting_type, description)
VALUES
    ('platform.maintenance.enabled', 'false', 'false', 'BOOLEAN', 'Bật/tắt chế độ bảo trì toàn hệ thống'),
    ('platform.upload.max_file_size_mb', '5', '5', 'INTEGER', 'Giới hạn dung lượng tải lên tệp tin tối đa (MB)'),
    ('platform.session.timeout_minutes', '30', '30', 'INTEGER', 'Thời hạn hiệu lực phiên đăng nhập mặc định (phút)'),
    ('platform.subscription.grace_period_days', '7', '7', 'INTEGER', 'Chính sách ân hạn thanh toán gói dịch vụ (ngày)'),
    ('platform.notification.email_sender_policy', '{"maxRetries":3,"backoffSeconds":[300,900,3600]}', '{"maxRetries":3,"backoffSeconds":[300,900,3600]}', 'JSON', 'Cấu hình chính sách chuyển phát và thử lại email nền tảng')
ON CONFLICT (setting_key) DO NOTHING;
