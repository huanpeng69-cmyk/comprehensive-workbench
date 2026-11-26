-- 放宽 salary_record 的数值列：这些列兼容「=公式」字符串（NumLike），
-- 系统默认的实领公式自身就有 75 个字符，远超原本 varchar(64) 上限，
-- 导致带公式的工资表一导入就报 value too long for type character varying(64)。
-- 只放宽长度，不改类型、不动已有数据，回滚见 db/rollback/V22__rollback.sql

alter table salary_record alter column post_days type varchar(255);
alter table salary_record alter column post_salary type varchar(255);
alter table salary_record alter column title_allowance type varchar(255);
alter table salary_record alter column ot_days type varchar(255);
alter table salary_record alter column overtime type varchar(255);
alter table salary_record alter column bonus type varchar(255);
alter table salary_record alter column make_up type varchar(255);
alter table salary_record alter column seniority type varchar(255);
alter table salary_record alter column site_allowance type varchar(255);
alter table salary_record alter column due_total type varchar(255);
alter table salary_record alter column pension type varchar(255);
alter table salary_record alter column unemployment type varchar(255);
alter table salary_record alter column medical type varchar(255);
alter table salary_record alter column housing_fund type varchar(255);
alter table salary_record alter column annuity type varchar(255);
alter table salary_record alter column large_medical type varchar(255);
alter table salary_record alter column other_deduct type varchar(255);
alter table salary_record alter column child_edu type varchar(255);
alter table salary_record alter column continuing_edu type varchar(255);
alter table salary_record alter column housing_loan type varchar(255);
alter table salary_record alter column housing_rent type varchar(255);
alter table salary_record alter column elderly_care type varchar(255);
alter table salary_record alter column infant_care type varchar(255);
alter table salary_record alter column tax type varchar(255);
alter table salary_record alter column tax_adjust type varchar(255);
alter table salary_record alter column deduct type varchar(255);
alter table salary_record alter column net_total type varchar(255);
alter table salary_record alter column month_perf type varchar(255);
alter table salary_record alter column union_fee type varchar(255);
alter table salary_record alter column sign type varchar(255);
