-- Existing trials keep accepting comments.
ALTER TABLE trials ADD COLUMN allow_comments BOOLEAN NOT NULL DEFAULT TRUE;
