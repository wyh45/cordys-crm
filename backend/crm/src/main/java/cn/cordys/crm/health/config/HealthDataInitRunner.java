package cn.cordys.crm.health.config;

import cn.cordys.common.util.CodingUtils;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

/**
 * 预置「医生」「销售」演示角色与账号。
 * 医生角色仅持有 HEALTH:READ，登录只见健康管理菜单；销售账号绑定 sales_manager，不含 HEALTH:READ。
 * 全部使用 INSERT ... SELECT ... WHERE NOT EXISTS 按业务键幂等，可重复启动。
 */
@Component
@Order(20)
public class HealthDataInitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(HealthDataInitRunner.class);

    private static final String NOW = "UNIX_TIMESTAMP() * 1000";

    @Resource
    private DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) {
        String pwd = CodingUtils.md5("123456");
        String[] sqls = {
            // 医生角色
            "INSERT INTO sys_role (id, NAME, internal, data_scope, create_time, update_time, create_user, update_user, description, organization_id) "
                + "SELECT 'doctor', '医生', 1, 'ALL', " + NOW + ", " + NOW + ", 'admin', 'admin', '', '100001' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 'doctor')",
            // 医生角色仅授予 HEALTH:READ
            "INSERT INTO sys_role_permission (id, role_id, permission_id) "
                + "SELECT UUID_SHORT(), 'doctor', 'HEALTH:READ' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_permission WHERE role_id = 'doctor' AND permission_id = 'HEALTH:READ')",
            // 医生演示账号
            "INSERT INTO sys_user (id, NAME, email, password, gender, phone, language, last_organization_id, create_time, update_time, create_user, update_user) "
                + "SELECT 'doctor', '医生演示', 'doctor@cordys-crm.io', '" + pwd + "', 1, '13800000001', 'zh_CN', '100001', " + NOW + ", " + NOW + ", 'admin', 'admin' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 'doctor')",
            "INSERT INTO sys_user_role (id, role_id, user_id, create_time, update_time, create_user, update_user) "
                + "SELECT UUID_SHORT(), 'doctor', 'doctor', " + NOW + ", " + NOW + ", 'admin', 'admin' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE role_id = 'doctor' AND user_id = 'doctor')",
            "INSERT INTO sys_organization_user (id, organization_id, user_id, enable, create_time, update_time, create_user, update_user) "
                + "SELECT 'org_user_doctor', '100001', 'doctor', 1, " + NOW + ", " + NOW + ", 'admin', 'admin' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_organization_user WHERE user_id = 'doctor')",
            // 销售角色（配销售菜单权限，不含 HEALTH:READ）
            "INSERT INTO sys_role (id, NAME, internal, data_scope, create_time, update_time, create_user, update_user, description, organization_id) "
                + "SELECT 'demo_sales', '销售', 1, 'ALL', " + NOW + ", " + NOW + ", 'admin', 'admin', '', '100001' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 'demo_sales')",
            "INSERT INTO sys_role_permission (id, role_id, permission_id) "
                + "SELECT UUID_SHORT(), 'demo_sales', perm FROM ("
                + " SELECT 'CUSTOMER_MANAGEMENT:READ' perm UNION ALL SELECT 'CUSTOMER_MANAGEMENT_POOL:READ' UNION ALL"
                + " SELECT 'CLUE_MANAGEMENT:READ' UNION ALL SELECT 'CLUE_MANAGEMENT_POOL:READ' UNION ALL"
                + " SELECT 'OPPORTUNITY_MANAGEMENT:READ' UNION ALL SELECT 'OPPORTUNITY_QUOTATION:READ' UNION ALL"
                + " SELECT 'CONTRACT:READ' UNION ALL SELECT 'CONTRACT_PAYMENT_PLAN:READ' UNION ALL"
                + " SELECT 'ORDER:READ' UNION ALL SELECT 'PRODUCT_MANAGEMENT:READ' UNION ALL"
                + " SELECT 'DASHBOARD:READ'"
                + ") t WHERE NOT EXISTS (SELECT 1 FROM sys_role_permission x WHERE x.role_id = 'demo_sales' AND x.permission_id = t.perm)",
            // 医生成员角色（被创建的医生，只读 team + 健康，不能管成员）
            "INSERT INTO sys_role (id, NAME, internal, data_scope, create_time, update_time, create_user, update_user, description, organization_id) "
                + "SELECT 'doctor_member', '医生成员', 1, 'ALL', " + NOW + ", " + NOW + ", 'admin', 'admin', '', '100001' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 'doctor_member')",
            "INSERT INTO sys_role_permission (id, role_id, permission_id) "
                + "SELECT UUID_SHORT(), 'doctor_member', perm FROM ("
                + " SELECT 'HEALTH:READ' perm UNION ALL SELECT 'MEMBER:READ'"
                + ") t WHERE NOT EXISTS (SELECT 1 FROM sys_role_permission x WHERE x.role_id = 'doctor_member' AND x.permission_id = t.perm)",
            // 销售成员角色（被创建的销售，只读 team + 销售业务，不能管成员）
            "INSERT INTO sys_role (id, NAME, internal, data_scope, create_time, update_time, create_user, update_user, description, organization_id) "
                + "SELECT 'sales_member', '销售成员', 1, 'ALL', " + NOW + ", " + NOW + ", 'admin', 'admin', '', '100001' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 'sales_member')",
            "INSERT INTO sys_role_permission (id, role_id, permission_id) "
                + "SELECT UUID_SHORT(), 'sales_member', perm FROM ("
                + " SELECT 'CUSTOMER_MANAGEMENT:READ' perm UNION ALL SELECT 'CUSTOMER_MANAGEMENT_POOL:READ' UNION ALL"
                + " SELECT 'CLUE_MANAGEMENT:READ' UNION ALL SELECT 'CLUE_MANAGEMENT_POOL:READ' UNION ALL"
                + " SELECT 'OPPORTUNITY_MANAGEMENT:READ' UNION ALL SELECT 'OPPORTUNITY_QUOTATION:READ' UNION ALL"
                + " SELECT 'CONTRACT:READ' UNION ALL SELECT 'CONTRACT_PAYMENT_PLAN:READ' UNION ALL"
                + " SELECT 'ORDER:READ' UNION ALL SELECT 'PRODUCT_MANAGEMENT:READ' UNION ALL"
                + " SELECT 'DASHBOARD:READ' UNION ALL SELECT 'MEMBER:READ'"
                + ") t WHERE NOT EXISTS (SELECT 1 FROM sys_role_permission x WHERE x.role_id = 'sales_member' AND x.permission_id = t.perm)",
            // 销售账号（绑定 demo_sales，无 HEALTH:READ）
            "INSERT INTO sys_user (id, NAME, email, password, gender, phone, language, last_organization_id, create_time, update_time, create_user, update_user) "
                + "SELECT 'sales', '销售', 'sales@cordys-crm.io', '" + pwd + "', 1, '13800000002', 'zh_CN', '100001', " + NOW + ", " + NOW + ", 'admin', 'admin' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 'sales')",
            "INSERT INTO sys_user_role (id, role_id, user_id, create_time, update_time, create_user, update_user) "
                + "SELECT UUID_SHORT(), 'demo_sales', 'sales', " + NOW + ", " + NOW + ", 'admin', 'admin' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE role_id = 'demo_sales' AND user_id = 'sales')",
            "INSERT INTO sys_organization_user (id, organization_id, user_id, enable, create_time, update_time, create_user, update_user) "
                + "SELECT 'org_user_sales', '100001', 'sales', 1, " + NOW + ", " + NOW + ", 'admin', 'admin' "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_organization_user WHERE user_id = 'sales')",
            // 医生角色授予团队成员管理权限（只能管本角色账号）
            "INSERT INTO sys_role_permission (id, role_id, permission_id) "
                + "SELECT UUID_SHORT(), 'doctor', perm FROM ("
                + " SELECT 'MEMBER:READ' perm UNION ALL SELECT 'MEMBER:ADD' UNION ALL"
                + " SELECT 'MEMBER:UPDATE' UNION ALL SELECT 'MEMBER:DELETE' UNION ALL"
                + " SELECT 'MEMBER:RESET_PASSWORD'"
                + ") t WHERE NOT EXISTS (SELECT 1 FROM sys_role_permission x WHERE x.role_id = 'doctor' AND x.permission_id = t.perm)",
            // 销售角色授予团队成员管理权限（只能管本角色账号）
            "INSERT INTO sys_role_permission (id, role_id, permission_id) "
                + "SELECT UUID_SHORT(), 'demo_sales', perm FROM ("
                + " SELECT 'MEMBER:READ' perm UNION ALL SELECT 'MEMBER:ADD' UNION ALL"
                + " SELECT 'MEMBER:UPDATE' UNION ALL SELECT 'MEMBER:DELETE' UNION ALL"
                + " SELECT 'MEMBER:RESET_PASSWORD'"
                + ") t WHERE NOT EXISTS (SELECT 1 FROM sys_role_permission x WHERE x.role_id = 'demo_sales' AND x.permission_id = t.perm)",
            // 演示账号密码固定 123456（每次启动重置，保证可登录）
            "UPDATE sys_user SET password = '" + pwd + "' WHERE id IN ('doctor', 'sales')",
            // 清理演示账号的多余角色绑定，保证分级隔离（医生只绑 doctor，销售只绑 demo_sales）
            "DELETE FROM sys_user_role WHERE user_id = 'doctor' AND role_id != 'doctor'",
            "DELETE FROM sys_user_role WHERE user_id = 'sales' AND role_id != 'demo_sales'",
            // 演示账号补部门（getUserDetail INNER JOIN sys_department 需要非空 department_id）
            "UPDATE sys_organization_user SET department_id = '100001_root_dept' "
                + "WHERE user_id IN ('doctor', 'sales') AND (department_id IS NULL OR department_id = '')",
            // 管理员角色下的非演示账号降级为成员（只有 doctor/sales 演示号是管理员，被创建的账号都是只读成员）
            "UPDATE sys_user_role SET role_id = 'doctor_member' WHERE role_id = 'doctor' AND user_id <> 'doctor'",
            "UPDATE sys_user_role SET role_id = 'sales_member' WHERE role_id = 'demo_sales' AND user_id <> 'sales'"
        };
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            log.info("health demo data init on catalog={}", conn.getCatalog());
            for (String sql : sqls) {
                try {
                    int rows = stmt.executeUpdate(sql);
                    log.info("demo init ok (rows={}): {}", rows, sql.length() > 120 ? sql.substring(0, 120) + "..." : sql);
                } catch (Exception ex) {
                    log.warn("demo init skipped: {}", ex.getMessage());
                }
            }
            log.info("health demo data init done");
        } catch (Exception e) {
            log.warn("health demo data init skipped: {}", e.getMessage());
        }
    }
}
