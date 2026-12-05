-- V23 反向（手工执行，不参与 Flyway 扫描）：撤掉租户地基。
-- 顺序：先去掉各表的 tenant_id 列，再删 sys_tenant（无 FK 依赖，顺序其实无关紧要，保持清晰）。

alter table org_unit drop column if exists tenant_id;
alter table sys_user drop column if exists tenant_id;
alter table employee drop column if exists tenant_id;
alter table leave_record drop column if exists tenant_id;
alter table condolence drop column if exists tenant_id;
alter table process_instance drop column if exists tenant_id;
alter table salary_month drop column if exists tenant_id;
alter table salary_record drop column if exists tenant_id;
alter table perf_record drop column if exists tenant_id;
alter table notice drop column if exists tenant_id;
alter table party_fee drop column if exists tenant_id;
alter table file_attachment drop column if exists tenant_id;
alter table user_memory drop column if exists tenant_id;

drop table if exists sys_tenant;

delete from flyway_schema_history where version = '23';
