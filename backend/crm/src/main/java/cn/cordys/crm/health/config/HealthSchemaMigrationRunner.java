package cn.cordys.crm.health.config;

import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

@Component
public class HealthSchemaMigrationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(HealthSchemaMigrationRunner.class);

    @Resource
    private DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) {
        String[] sqls = {
            "ALTER TABLE health_follow_rule ADD COLUMN age_min INT NULL",
            "ALTER TABLE health_follow_rule ADD COLUMN age_max INT NULL",
            "ALTER TABLE health_follow_rule ADD COLUMN interval_unit VARCHAR(8) DEFAULT 'DAY'",
            "ALTER TABLE health_follow_record ADD COLUMN contact_status VARCHAR(32) NULL",
            "ALTER TABLE health_archive ADD COLUMN unit VARCHAR(128) NULL",
            "CREATE TABLE IF NOT EXISTS health_remark (id VARCHAR(32) PRIMARY KEY, customer_id VARCHAR(32) NULL, title VARCHAR(255) NOT NULL, content TEXT NULL, remind_time BIGINT NULL, status VARCHAR(16) DEFAULT 'PENDING', create_user VARCHAR(32) NULL, organization_id VARCHAR(32) NULL, create_time BIGINT NULL, update_time BIGINT NULL)",
            "ALTER TABLE health_remark ADD COLUMN update_user VARCHAR(32) NULL",
            "ALTER TABLE health_remark ADD COLUMN source VARCHAR(32) DEFAULT 'MANUAL'",
            "INSERT INTO sys_module (id, organization_id, module_key, enable, pos, create_user, create_time, update_user, update_time) SELECT UUID_SHORT(), '100001', 'agent', true, 8, 'admin', UNIX_TIMESTAMP()*1000, 'admin', UNIX_TIMESTAMP()*1000 FROM dual WHERE NOT EXISTS (SELECT 1 FROM sys_module WHERE module_key='agent' AND organization_id='100001')",
            "UPDATE sys_module SET enable=true WHERE module_key='agent'",
            "UPDATE sys_role SET name='销售' WHERE id='demo_sales'",
            "UPDATE sys_user SET name='销售' WHERE id='sales'",
            "INSERT INTO sys_organization (id, name, create_time, update_time, create_user, update_user) SELECT '100001', 'default', UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, 'admin', 'admin' FROM dual WHERE NOT EXISTS (SELECT 1 FROM sys_organization WHERE id='100001')",
            "INSERT INTO sys_department (id, name, organization_id, parent_id, pos, create_time, update_time, create_user, update_user, resource, resource_id) SELECT '100001_root_dept', '公司名称', '100001', 'NONE', 100001, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, 'admin', 'admin', 'INTERNAL', NULL FROM dual WHERE NOT EXISTS (SELECT 1 FROM sys_department WHERE id='100001_root_dept')",
            "ALTER TABLE health_examination MODIFY COLUMN result_value VARCHAR(2000)",
            "ALTER TABLE health_examination MODIFY COLUMN reference_range VARCHAR(2000)",
            "ALTER TABLE health_examination ADD COLUMN item_code VARCHAR(128) NULL",
            "ALTER TABLE health_examination ADD COLUMN unit VARCHAR(64) NULL"
        };
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            log.info("health schema migration on catalog={}", conn.getCatalog());
            for (String sql : sqls) {
                try {
                    stmt.execute(sql);
                    log.info("alter ok: {}", sql);
                } catch (Exception ex) {
                    log.warn("alter skipped: {} | {}", sql, ex.getMessage());
                }
            }
            log.info("health schema migration done");
            try (var rs = stmt.executeQuery("SELECT (SELECT COUNT(*) FROM sys_organization) AS org_cnt, (SELECT COUNT(*) FROM sys_department) AS dept_cnt")) {
                if (rs.next()) {
                    log.info("Verification: sys_organization={} rows, sys_department={} rows", rs.getInt("org_cnt"), rs.getInt("dept_cnt"));
                }
            }
        } catch (Exception e) {
            log.warn("health schema migration skipped: {}", e.getMessage());
        }
    }
}
