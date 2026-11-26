-- 商业化前脱敏：把 V10 写入的真实单位名改为虚构示例名。
-- 1) 公司全称：真实集团名 + 南方/北方/华东公司 → 示范建工集团第一/二/三分公司
-- 2) 组织路径 full_path 前缀（简称）同步改名，下级项目部/部门的路径一并更新
-- V10 已执行过，按 Flyway 规则不修改其原文（否则 checksum 校验失败），由本迁移覆盖其结果。
-- 定位公司仍按 type / parent_id / company_id，名称与路径只是展示字段（方案 §9.2 纪律不变）。
-- 幂等：只匹配旧名/旧路径，重复执行无副作用。
-- 反向脚本：db/rollback/V21__rollback.sql

update org_unit
   set name = '示范建工集团第一分公司'
 where type = 'COMPANY' and name in ('中国水利水电第六工程局有限公司南方公司', '示范建工集团南方公司');
update org_unit
   set name = '示范建工集团第二分公司'
 where type = 'COMPANY' and name in ('中国水利水电第六工程局有限公司北方公司', '示范建工集团北方公司');
update org_unit
   set name = '示范建工集团第三分公司'
 where type = 'COMPANY' and name in ('中国水利水电第六工程局有限公司华东公司', '示范建工集团华东公司');

update org_unit
   set full_path = '第一分公司' || substr(full_path, 5)
 where full_path = '南方公司' or full_path like '南方公司/%';
update org_unit
   set full_path = '第二分公司' || substr(full_path, 5)
 where full_path = '北方公司' or full_path like '北方公司/%';
update org_unit
   set full_path = '第三分公司' || substr(full_path, 5)
 where full_path = '华东公司' or full_path like '华东公司/%';

-- 3) 已入库的演示通知标题（NoticeDataSeeder 只在空表时播种，历史行需迁移修正）
update notice
   set title = '关于印发《公司差旅费报销管理办法（2025版）》的宣贯通知'
 where title = '关于印发《南方公司出差旅费报销管理办法（2025版）》的宣贯通知';
