-- 回滚 V22：把数值列收回 varchar(64)。
-- 注意：若库里已存在长度 > 64 的公式值，下列语句会报 value too long，
-- 需先处理（把公式算成数字落库，或清理该行）再回滚。这是刻意保留的失败信号，
-- 不做静默截断——截断工资公式比报错更危险。

alter table salary_record alter column post_days type varchar(64);
alter table salary_record alter column post_salary type varchar(64);
alter table salary_record alter column title_allowance type varchar(64);
alter table salary_record alter column ot_days type varchar(64);
alter table salary_record alter column overtime type varchar(64);
alter table salary_record alter column bonus type varchar(64);
alter table salary_record alter column make_up type varchar(64);
alter table salary_record alter column seniority type varchar(64);
alter table salary_record alter column site_allowance type varchar(64);
alter table salary_record alter column due_total type varchar(64);
alter table salary_record alter column pension type varchar(64);
alter table salary_record alter column unemployment type varchar(64);
alter table salary_record alter column medical type varchar(64);
alter table salary_record alter column housing_fund type varchar(64);
alter table salary_record alter column annuity type varchar(64);
alter table salary_record alter column large_medical type varchar(64);
alter table salary_record alter column other_deduct type varchar(64);
alter table salary_record alter column child_edu type varchar(64);
alter table salary_record alter column continuing_edu type varchar(64);
alter table salary_record alter column housing_loan type varchar(64);
alter table salary_record alter column housing_rent type varchar(64);
alter table salary_record alter column elderly_care type varchar(64);
alter table salary_record alter column infant_care type varchar(64);
alter table salary_record alter column tax type varchar(64);
alter table salary_record alter column tax_adjust type varchar(64);
alter table salary_record alter column deduct type varchar(64);
alter table salary_record alter column net_total type varchar(64);
alter table salary_record alter column month_perf type varchar(64);
alter table salary_record alter column union_fee type varchar(64);
alter table salary_record alter column sign type varchar(64);
