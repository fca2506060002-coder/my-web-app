-- Existing trials receive 'OTHER' through the temporary default.
ALTER TABLE trials ADD COLUMN category VARCHAR(50) NOT NULL DEFAULT 'OTHER';

-- New trials must always choose a category in the application.
ALTER TABLE trials ALTER COLUMN category DROP DEFAULT;

ALTER TABLE trials ADD CONSTRAINT chk_trials_category
    CHECK (category IN ('CHEATING', 'VALUES', 'MONEY', 'CONTACT', 'OTHER'));

-- Supports filtering the home feed by category in newest-first order.
CREATE INDEX idx_trials_category_created_at_id
    ON trials (category, created_at DESC, id DESC);
