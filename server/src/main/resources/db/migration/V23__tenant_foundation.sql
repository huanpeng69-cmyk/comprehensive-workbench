-- 阶段 B：多租户地基（docs/decisions/2026-11-23-saas-multi-tenant.md ADR-T001/T002，节选自已丢失的原设计稿）。
-- 范围克制：本迁移只新增 sys_tenant 表 + 13 张隔离表的 tenant_id 列并回填默认租户，
-- 不改任何唯一约束、不开行级安全、不改查询逐一注入租户条件——现有单租户行为不变（阶段 B 验收标准）。
-- 强制隔离（Hibernate @TenantId 自动过滤 + PostgreSQL RLS）留给阶段 C/D，到时按本迁移留的 tenant_id 列实施。
-- 幂等：全部 if not exists / where tenant_id is null，可重复执行。
-- 反向脚本：db/rollback/V23__rollback.sql

-- ---------------------------------------------------------------------------
-- 1) 租户表：一个付费客户 = 一个租户；company 归属 tenant（ADR-T001）。
-- ---------------------------------------------------------------------------
create table if not exists sys_tenant (
  id             bigserial primary key,
  code           varchar(32)  not null unique,
  name           varchar(128) not null,
  status         varchar(16)  not null default 'ACTIVE',
  plan_code      varchar(32)  not null default 'DEFAULT',
  max_users      integer,
  expire_at      timestamp,
  deploy_mode    varchar(16)  not null default 'SHARED',
  datasource_key varchar(64),
  created_at     timestamp    not null default now()
);

comment on table sys_tenant is '付费客户（ADR-T001）；本期只有默认租户，平台开通/套餐/计量留给阶段 E（ADR-T006）。';

insert into sys_tenant (id, code, name, status, plan_code, deploy_mode)
select 1, 'default', '示范建工集团', 'ACTIVE', 'DEFAULT', 'SHARED'
where not exists (select 1 from sys_tenant where id = 1);

-- ---------------------------------------------------------------------------
-- 2) 结构：新增 tenant_id（先可空，回填后再收紧为 NOT NULL）
-- ---------------------------------------------------------------------------
alter table org_unit add column if not exists tenant_id bigint;
alter table sys_user add column if not exists tenant_id bigint;
alter table employee add column if not exists tenant_id bigint;
alter table leave_record add column if not exists tenant_id bigint;
alter table condolence add column if not exists tenant_id bigint;
alter table process_instance add column if not exists tenant_id bigint;
alter table salary_month add column if not exists tenant_id bigint;
alter table salary_record add column if not exists tenant_id bigint;
alter table perf_record add column if not exists tenant_id bigint;
alter table notice add column if not exists tenant_id bigint;
alter table party_fee add column if not exists tenant_id bigint;
alter table file_attachment add column if not exists tenant_id bigint;
alter table user_memory add column if not exists tenant_id bigint;

comment on column org_unit.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column sys_user.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column employee.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column leave_record.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column condolence.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column process_instance.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column salary_month.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column salary_record.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column perf_record.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column notice.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column party_fee.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column file_attachment.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';
comment on column user_memory.tenant_id is '所属租户（sys_tenant.id）；阶段 B 只建字段与默认租户回填，强制隔离留给阶段 C/D（ADR-T002）。';

-- ---------------------------------------------------------------------------
-- 3) 回填：现有数据全部归默认租户（id=1）
-- ---------------------------------------------------------------------------
-- org_unit：现有数据只属于一个客户（示范建工集团，下辖 3 家分公司），一律回填默认租户。
-- 多租户后新客户的 COMPANY 行由平台运营面指定 tenant_id，见 ADR-T006（阶段 E，本期未实现）。
update org_unit set tenant_id = 1 where tenant_id is null;

-- sys_user：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update sys_user t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- employee：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update employee t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- leave_record：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update leave_record t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- condolence：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update condolence t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- process_instance：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update process_instance t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- salary_month：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update salary_month t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- salary_record：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update salary_record t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- perf_record：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update perf_record t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- notice：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update notice t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- party_fee：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update party_fee t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- file_attachment：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update file_attachment t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;
-- user_memory：经 company_id 上溯到 org_unit 的 tenant_id；org_unit 缺记录或未回填时落默认租户，不留 null。
update user_memory t
   set tenant_id = coalesce(
         (select o.tenant_id from org_unit o where o.id = t.company_id),
         1)
 where t.tenant_id is null;

-- ---------------------------------------------------------------------------
-- 4) NOT NULL 收紧：租户是硬维度，插入时漏填必须当场失败。
-- ---------------------------------------------------------------------------
alter table org_unit alter column tenant_id set not null;
alter table sys_user alter column tenant_id set not null;
alter table employee alter column tenant_id set not null;
alter table leave_record alter column tenant_id set not null;
alter table condolence alter column tenant_id set not null;
alter table process_instance alter column tenant_id set not null;
alter table salary_month alter column tenant_id set not null;
alter table salary_record alter column tenant_id set not null;
alter table perf_record alter column tenant_id set not null;
alter table notice alter column tenant_id set not null;
alter table party_fee alter column tenant_id set not null;
alter table file_attachment alter column tenant_id set not null;
alter table user_memory alter column tenant_id set not null;
