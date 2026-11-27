ALTER TABLE users ADD COLUMN deleted_at DATETIME(6) NULL;

ALTER TABLE appointments ADD COLUMN availability_id INT NULL;
ALTER TABLE appointments ADD COLUMN reminder_sent BOOLEAN DEFAULT FALSE NOT NULL;

ALTER TABLE appointments
    ADD CONSTRAINT chk_appointment_time CHECK (time_slot_start < time_slot_end);

ALTER TABLE availabilities
    ADD CONSTRAINT chk_availability_time CHECK (time_slot_start < time_slot_end);

ALTER TABLE appointments
    ADD CONSTRAINT appointment_availability_fk FOREIGN KEY (availability_id) REFERENCES availabilities (availability_id);

CREATE TABLE password_reset_tokens (
    token_id INT AUTO_INCREMENT,
    user_id INT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6) NULL,
    CONSTRAINT password_reset_token_pk PRIMARY KEY (token_id),
    CONSTRAINT password_reset_token_user_fk FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
);

CREATE INDEX idx_password_reset_token_hash ON password_reset_tokens (token_hash);
