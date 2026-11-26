-- V21 反向（手工执行，不参与 Flyway 扫描）：恢复 V10 的简称路径。
-- 全称只恢复为示范名，不写真实单位名（本仓库为脱敏演示版）。
update org_unit
   set full_path = '南方公司' || substr(full_path, 6)
 where full_path = '第一分公司' or full_path like '第一分公司/%';
update org_unit
   set full_path = '北方公司' || substr(full_path, 6)
 where full_path = '第二分公司' or full_path like '第二分公司/%';
update org_unit
   set full_path = '华东公司' || substr(full_path, 6)
 where full_path = '第三分公司' or full_path like '第三分公司/%';
update org_unit set name = '示范建工集团南方公司'
 where type = 'COMPANY' and name = '示范建工集团第一分公司';
update org_unit set name = '示范建工集团北方公司'
 where type = 'COMPANY' and name = '示范建工集团第二分公司';
update org_unit set name = '示范建工集团华东公司'
 where type = 'COMPANY' and name = '示范建工集团第三分公司';
delete from flyway_schema_history where version = '21';
