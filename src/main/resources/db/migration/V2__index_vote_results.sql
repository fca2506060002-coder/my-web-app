CREATE INDEX idx_votes_trial_id_choice
    ON votes (trial_id, choice);
