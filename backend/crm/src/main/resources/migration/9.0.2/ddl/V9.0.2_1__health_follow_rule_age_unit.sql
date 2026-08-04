ALTER TABLE health_follow_rule ADD COLUMN age_min INT NULL COMMENT '年龄下限(含)';
ALTER TABLE health_follow_rule ADD COLUMN age_max INT NULL COMMENT '年龄上限(含)';
ALTER TABLE health_follow_rule ADD COLUMN interval_unit VARCHAR(8) NULL DEFAULT 'DAY' COMMENT '间隔单位 DAY/HOUR/MINUTE';
