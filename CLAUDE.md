# CordysCRM — Project Context

## Project Purpose
本项目唯一宗旨：**通过健康管理功能（健康档案、体检同步、AI解读、随访推送）促使客户再到体检中心消费复查**。所有功能设计都应服务于引导客户回访体检中心这一核心目标。

## Tech Stack
- **Frontend**: Vue 3 (Composition API, `<script setup>`), Naive UI, TypeScript, Vite 7, pnpm monorepo
- **Backend**: Java 21, Spring Boot 3.5.11, MyBatis (custom BaseMapper), Apache Shiro, Flyway（依赖在，但已禁用不执行）
- **Database**: MySQL 9.6 (MariaDB), JDBC `root:wyh123@127.0.0.1:3306/cordys_crm`
- **AI**: Dify API at `http://220.163.111.166/v1`, key `app-05l01mm5RV8dfxUJdIxY6ALG`

## Key Paths
```
frontend/packages/lib-shared/api/modules/health.ts   — API 函数 + 类型定义（共享层）
frontend/packages/lib-shared/api/requrls/health.ts    — URL 常量
frontend/packages/web/src/api/modules/index.ts        — Web 层导出（必须手动加新函数）
frontend/packages/web/src/router/routes/modules/health.ts — 路由定义
frontend/packages/web/src/enums/routeEnum.ts          — 路由枚举
frontend/packages/web/src/views/health/               — 页面 + 组件
frontend/packages/web/src/views/health/locale/        — i18n (zh-CN.ts, en-US.ts)
backend/crm/src/main/java/cn/cordys/crm/health/       — 后端健康模块
backend/crm/src/main/java/cn/cordys/crm/health/config/HealthSchemaMigrationRunner.java — 启动时执行加表加列 SQL
backend/crm/src/main/resources/migration/             — Flyway 迁移文件（当前不会执行）
```

## Critical: BaseMapper Behavior
- `BaseMapper.insert(entity)` 生成 INSERT 包含 **ALL entity fields**，不只是非 null 字段
- `BaseMapper.updateById(entity)` 生成 UPDATE SET **ALL fields**
- **给 entity 加字段但没有 DB column = SQL error "Unknown column"**
- **解决方案**：先在 HealthSchemaMigrationRunner.sqls 加列 → 再加 entity field → rebuild → restart

## Critical: 加表加列（Flyway 不执行）
- Flyway 在本地和线上都不运行：`Application.java` 的 `@PropertySource` 不分环境都会加载 `commons-local.properties`，其中 `spring.flyway.enabled=false` 覆盖了 `commons.properties` 的 `true`
- 放进 `migration/` 的新迁移文件不会执行（线上历史表 `cordys_crm_version` 停在 9.0.3.1）
- **加表加列只认一个地方**：`HealthSchemaMigrationRunner.sqls` 数组末尾追加 SQL，启动时逐条执行，失败只打 warn、不中断启动
  - 建表用 `CREATE TABLE IF NOT EXISTS ...`，补数据用 `INSERT ... SELECT ... WHERE NOT EXISTS`（幂等）
  - `ALTER TABLE ... ADD COLUMN` 不幂等：第二次启动起会报 Duplicate column，日志里的 `alter skipped` 属正常
  - 启动日志出现 `alter ok: <SQL>` 才算执行成功
- **不要打开 Flyway**：未执行的迁移（如 9.0.4）会因列已存在而失败，可能导致启动不了；要启用先把迁移改成幂等或在历史表里标记为已执行

## Frontend Architecture
- **API 三层结构**: lib-shared 定义 → web index.ts 重新导出 → 组件 import from `@/api/modules`
- **新 API 函数必须同时加到**：lib-shared/api/modules/health.ts（函数定义 + 返回对象）+ web/api/modules/index.ts（export 解构）
- **路由枚举**：修改 routes/health.ts 后同步更新 enums/routeEnum.ts
- **i18n**：zh-CN.ts 和 en-US.ts 必须同时更新，key 不能漏
- CrmTable 列定义用 `dataKey` 不是 `key`
- CrmFormCreateDrawer 依赖 form-design 后台配置，如果 FormDesignKey 对应的配置为空则抽屉空白

## Backend Architecture
- Controller `@RequestMapping("/health/archive")` + method `@PostMapping("/page")` = `POST /health/archive/page`
- Service 用 `@Resource private BaseMapper<Entity> mapper` 注入，不写 XML
- 分页用 PageHelper：`PageHelper.startPage(page, size)` → `mapper.select(criteria)` → 返回 `Page<Entity>`
- 删除用 `@PostMapping("/delete")` + `@RequestBody Map<String, String> params` 取 `params.get("id")`
- 子资源路径：`/health/archive/allergy/save`、`/health/archive/allergy/{archiveId}` 等

## Known Data Issues
- **Gender 字段**：DB 存的是 "男"/"女"（中文），前端表单发 MALE/FEMALE。编辑加载和详情展示都需要兼容两种值
- **HealthArchive 表字段**：customerName, gender, age, bloodType, height, weight, phone, idcardNo, archiveNo, bloodPressure, heartRate, riskScore, smoking, drinking, sleepQuality, exercise, diet, bloodSugar

## Run Commands
```bash
# Backend rebuild + start
cd /home/wyhubuntu/project/CordysCRM-main
./mvnw -pl backend/app -am package -DskipTests -q
kill $(pgrep -f "app-main.jar") 2>/dev/null
java -jar backend/app/target/app-main.jar --server.port=8081 > /tmp/backend.log 2>&1 &

# Frontend dev server
cd /home/wyhubuntu/project/CordysCRM-main/frontend
pnpm --filter @cordys/web run dev

# Check health
curl -s http://localhost:8081/ && echo "backend OK"
curl -s http://localhost:5173 | head -c 100  # frontend OK
```

## Deleted/Removed Features
- 路由 `push` 和 `rule` 已删除，只保留 5 个子路由：archive, examination, follow, knowledge, ai
- `healthPushPanel.vue`、`healthExamAbnormal.vue` 已删除

<!-- code-review-graph MCP tools -->
## MCP Tools: code-review-graph

**IMPORTANT: This project has a knowledge graph. ALWAYS use the
code-review-graph MCP tools BEFORE using Grep/Glob/Read to explore
the codebase.** The graph is faster, cheaper (fewer tokens), and gives
you structural context (callers, dependents, test coverage) that file
scanning cannot.

### When to use graph tools FIRST

- **Exploring code**: `semantic_search_nodes` or `query_graph` instead of Grep
- **Understanding impact**: `get_impact_radius` instead of manually tracing imports
- **Code review**: `detect_changes` + `get_review_context` instead of reading entire files
- **Finding relationships**: `query_graph` with callers_of/callees_of/imports_of/tests_for
- **Architecture questions**: `get_architecture_overview` + `list_communities`

Fall back to Grep/Glob/Read **only** when the graph doesn't cover what you need.

### Key Tools

| Tool | Use when |
| ------ | ---------- |
| `detect_changes` | Reviewing code changes — gives risk-scored analysis |
| `get_review_context` | Need source snippets for review — token-efficient |
| `get_impact_radius` | Understanding blast radius of a change |
| `get_affected_flows` | Finding which execution paths are impacted |
| `query_graph` | Tracing callers, callees, imports, tests, dependencies |
| `semantic_search_nodes` | Finding functions/classes by name or keyword |
| `get_architecture_overview` | Understanding high-level codebase structure |
| `refactor_tool` | Planning renames, finding dead code |

### Workflow

1. The graph auto-updates on file changes (via hooks).
2. Use `detect_changes` for code review.
3. Use `get_affected_flows` to understand impact.
4. Use `query_graph` pattern="tests_for" to check coverage.
