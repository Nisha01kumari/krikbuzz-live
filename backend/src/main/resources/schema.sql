-- Krikbuzz Live schema (MySQL 8). Safe to run on every startup: every statement is idempotent.

CREATE TABLE IF NOT EXISTS users (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  email         VARCHAR(255) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  name          VARCHAR(100) NOT NULL,
  role          VARCHAR(10)  NOT NULL DEFAULT 'fan',
  created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT chk_users_role CHECK (role IN ('fan','admin'))
);

CREATE TABLE IF NOT EXISTS matches (
  id            VARCHAR(32) PRIMARY KEY,
  team_a        VARCHAR(60) NOT NULL,
  team_b        VARCHAR(60) NOT NULL,
  status        VARCHAR(20) NOT NULL DEFAULT 'live',
  current_cycle INT         NOT NULL DEFAULT 1,
  overs_limit   INT         NOT NULL DEFAULT 20,
  created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS balls (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  match_id      VARCHAR(32) NOT NULL,
  seq           BIGINT      NOT NULL,
  cycle         INT         NOT NULL,
  innings       INT         NOT NULL,
  over_no       INT         NOT NULL,
  ball_in_over  INT         NOT NULL,
  batter        VARCHAR(60) NOT NULL,
  bowler        VARCHAR(60) NOT NULL,
  runs          INT         NOT NULL DEFAULT 0,
  extra_type    VARCHAR(10) NOT NULL DEFAULT 'none',
  extras        INT         NOT NULL DEFAULT 0,
  is_legal      BOOLEAN     NOT NULL,
  wicket        BOOLEAN     NOT NULL DEFAULT FALSE,
  wicket_type   VARCHAR(20) NULL,
  commentary    VARCHAR(300) NULL,
  ts            BIGINT      NOT NULL,
  CONSTRAINT fk_balls_match FOREIGN KEY (match_id) REFERENCES matches(id),
  CONSTRAINT uq_balls_match_seq UNIQUE (match_id, seq),
  INDEX idx_balls_over (match_id, cycle, innings, over_no)
);

CREATE TABLE IF NOT EXISTS predictions (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  match_id   VARCHAR(32) NOT NULL,
  cycle      INT         NOT NULL,
  user_id    BIGINT      NOT NULL,
  innings    INT         NOT NULL,
  over_no    INT         NOT NULL,
  bucket     VARCHAR(5)  NOT NULL,
  scored     BOOLEAN     NOT NULL DEFAULT FALSE,
  points     INT         NOT NULL DEFAULT 0,
  created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_pred_match FOREIGN KEY (match_id) REFERENCES matches(id),
  CONSTRAINT fk_pred_user  FOREIGN KEY (user_id)  REFERENCES users(id),
  CONSTRAINT chk_pred_bucket CHECK (bucket IN ('0-5','6-10','11+')),
  CONSTRAINT uq_pred_one_per_over UNIQUE (match_id, cycle, user_id, innings, over_no)
);

CREATE TABLE IF NOT EXISTS chat_messages (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  match_id   VARCHAR(32)  NOT NULL,
  user_id    BIGINT       NOT NULL,
  text       VARCHAR(300) NOT NULL,
  created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_chat_match FOREIGN KEY (match_id) REFERENCES matches(id),
  CONSTRAINT fk_chat_user  FOREIGN KEY (user_id)  REFERENCES users(id),
  INDEX idx_chat_match (match_id, id)
);

-- The always-live demo match.
INSERT IGNORE INTO matches (id, team_a, team_b, status, current_cycle, overs_limit)
VALUES ('demo', 'India', 'Australia', 'live', 1, 20);
