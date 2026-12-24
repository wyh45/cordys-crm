<template>
  <div class="help-manual">
    <div class="help-sidebar">
      <n-menu
        :value="activeSection"
        :options="menuOptions"
        :default-expanded-keys="expandedKeys"
        @update:value="scrollToSection"
      />
    </div>
    <div ref="contentRef" class="help-content">
      <div class="help-header">
        <h1>昊邦健康管理系统 — 使用手册</h1>
        <p class="help-subtitle">适用于体检中心客户健康管理、随访跟进与AI智能解读场景</p>
      </div>

      <section id="overview">
        <h2>一、系统概述</h2>
        <p>昊邦健康管理系统围绕"体检客户回访"这一核心目标设计，通过体检数据同步、AI智能解读、随访规则评估、消息提醒等功能，帮助体检中心持续跟进客户健康状况，引导客户到体检中心再次消费。</p>
        <p><strong>核心业务流程：</strong>同步体检数据 → AI解读异常项 → 随访规则评估 → 电话/短信随访 → 客户回访体检中心</p>
        <p><strong>系统角色：</strong></p>
        <n-table :single-line="false" size="small" style="margin: 12px 0">
          <thead><tr><th>角色</th><th>权限范围</th></tr></thead>
          <tbody>
            <tr><td>管理员</td><td>系统全部功能，包括组织架构、角色权限、系统设置</td></tr>
            <tr><td>医生/健康管理师</td><td>健康管理模块：体检管理、健康档案、随访管理、AI解读、知识库、消息提醒</td></tr>
            <tr><td>销售</td><td>客户管理模块：客户列表、商机、合同等</td></tr>
          </tbody>
        </n-table>
      </section>

      <section id="quickstart">
        <h2>二、快速入门</h2>
        <h3>2.1 首次登录</h3>
        <p>联系系统管理员获取账号和初始密码，登录后建议立即修改密码。</p>

        <h3>2.2 创建组织架构</h3>
        <p>登录后依次进入 <strong>系统 → 组织架构</strong>，页面左侧显示部门树。系统已预置顶级部门"公司名称"。</p>
        <p><strong>添加子部门：</strong>选中父部门，点击搜索框旁的 <strong>+</strong> 按钮，输入部门名称确认。</p>
        <p><strong>添加成员：</strong>选中部门，点击右侧的<strong>添加成员</strong>按钮，填写姓名、手机号、密码为手机号后六位，选择部门后提交。</p>

        <h3>2.3 分配角色</h3>
        <p>进入 <strong>系统 → 角色管理</strong>，找到 doctor 或 demo_sales 角色，点击<strong>添加成员</strong>，勾选刚创建的成员账号。</p>
        <p>此时该成员即可用自己的手机号和密码登录，看到对应角色的功能页面。</p>
      </section>

      <section id="exam">
        <h2>三、体检管理</h2>
        <h3>3.1 功能说明</h3>
        <p>体检管理用于查看所有体检客户的检查项目、异常指标，是健康管理的起点。数据来源于对接的体检系统API。</p>
        <p>页面顶部以统计卡片直观展示关键运营指标：</p>
        <ul>
          <li><strong>体检数据总数：</strong>累计同步入库的体检记录总条数</li>
          <li><strong>异常客户数 / 异常率：</strong>按检查数值超出参考范围自动判定的异常客户数及占比（不依赖体检系统返回的异常标记）</li>
          <li><strong>每日同步客户数：</strong>近14天每天的同步客户人数，便于掌握数据接入进度，确认自动同步是否正常</li>
        </ul>

        <h3>3.2 数据同步</h3>
        <p>系统支持两种同步方式：</p>
        <ol>
          <li><strong>手动同步：</strong>点击页面右上角<strong>同步</strong>按钮，选择日期后执行单日数据拉取。</li>
          <li><strong>自动同步：</strong>系统每日凌晨2点自动执行前一天的数据同步任务，无需人工干预。</li>
        </ol>
        <p>同步成功后，新体检数据将立即出现在列表中。</p>

        <h3>3.3 筛选功能</h3>
        <p>支持多维度筛选，快速定位目标客户：</p>
        <ul>
          <li><strong>关键词搜索：</strong>按客户姓名、手机号、身份证号、档案号模糊搜索</li>
          <li><strong>日期范围：</strong>限定体检日期区间</li>
          <li><strong>年龄段：</strong>筛选特定年龄范围的客户</li>
          <li><strong>风险评分：</strong>筛选特定风险等级的客户</li>
          <li><strong>单位：</strong>按体检单位筛选</li>
          <li><strong>排序：</strong>按异常项数量升序/降序排列</li>
        </ul>

        <h3>3.4 查看详情</h3>
        <p>点击任意客户行，进入该客户的体检详情页，可查看每一项检查的具体结果、参考范围和异常标识。</p>
      </section>

      <section id="archive">
        <h2>四、健康档案</h2>
        <h3>4.1 功能说明</h3>
        <p>健康档案是每个客户的核心数据载体，包含基本信息、过敏史、既往病史、疫苗接种、生活方式等子档案。</p>

        <h3>4.2 创建档案</h3>
        <p>点击<strong>新建档案</strong>，填写客户基本信息（姓名、性别、年龄、手机号、身份证号等）。体检同步时若客户不存在会自动创建健康档案。</p>

        <h3>4.3 子档案管理</h3>
        <ul>
          <li><strong>过敏史：</strong>记录药物、食物等过敏信息</li>
          <li><strong>既往病史：</strong>记录疾病名称、诊断日期、治疗状态</li>
          <li><strong>疫苗接种：</strong>记录疫苗名称、接种日期、下次接种日期</li>
          <li><strong>生活方式：</strong>记录吸烟、饮酒、运动、饮食、睡眠等习惯</li>
        </ul>
        <p>在档案详情页点击各个子档案的<strong>添加</strong>按钮即可录入。</p>
      </section>

      <section id="follow">
        <h2>五、随访管理</h2>
        <h3>5.1 功能说明</h3>
        <p>随访管理是系统的核心模块，根据预设规则自动匹配需要随访的客户，支持电话、短信两种随访方式。</p>

        <h3>5.2 随访规则</h3>
        <p>规则是自动随访判断的依据。每条规则包含以下要素：</p>
        <ul>
          <li><strong>关注检查项：</strong>如"胸部CT""颈部淋巴""血常规"等，支持多个项目</li>
          <li><strong>随访方式：</strong>电话或短信</li>
          <li><strong>随访间隔：</strong>如7天、14天、30天，随访后下次才能再次随访的冷却期间</li>
          <li><strong>年龄范围：</strong>可选限制规则适用的客户年龄</li>
          <li><strong>启用状态：</strong>可随时开关规则</li>
        </ul>
        <p>进入<strong>随访规则</strong>页面可查看、新增、编辑、删除、启用/禁用规则。</p>

        <h3>5.3 规则评估</h3>
        <p>系统根据规则自动计算匹配的客户列表：</p>
        <ol>
          <li>进入<strong>随访管理</strong>页面</li>
          <li>系统自动展示匹配规则的客户，按匹配数量排序</li>
          <li>每条客户行显示命中的规则、检查项、建议随访方式、冷却时间</li>
          <li>点击客户行展开详细匹配信息</li>
        </ol>

        <h3>5.4 电话随访</h3>
        <p>对匹配客户点击<strong>电话按钮</strong>，弹出电话随访窗口：</p>
        <ul>
          <li><strong>已联系：</strong>标记为该次随访成功，记录随访结果，按规则间隔设置下次随访时间</li>
          <li><strong>未接通：</strong>标记为未接通，可选择下次重拨间隔，系统自动生成提醒消息</li>
          <li><strong>拒绝：</strong>标记为客户拒绝，延长随访间隔</li>
        </ul>
        <p>系统自动记录每次电话随访的历史，点击<strong>电话N次</strong>可查看。</p>

        <h3>5.5 短信推送</h3>
        <p>点击<strong>短信按钮</strong>，系统通过腾讯云短信平台向客户手机发送健康建议短信。发送前可预览短信内容，发送后自动记录。</p>

        <h3>5.6 随访记录</h3>
        <p>匹配列表中每个客户都显示累计的电话/短信次数。点击次数标签弹出历史记录窗口，展示每次随访的日期、状态和结果。</p>
      </section>

      <section id="ai">
        <h2>六、AI智能解读</h2>
        <h3>6.1 功能说明</h3>
        <p>对接 Dify AI 平台，对客户体检数据进行智能分析，生成通俗易懂的健康解读报告和风险评估。</p>

        <h3>6.2 AI解读</h3>
        <ol>
          <li>进入<strong>AI解读</strong>页面，选择客户和日期范围</li>
          <li>系统自动加载该客户在此期间的全部体检项目</li>
          <li>点击<strong>开始解读</strong>，AI分析各项检查结果</li>
          <li>生成结构化的解读报告，包含每项的临床意义和健康建议</li>
          <li>解读结果自动保存，可在页面顶部查看历史解读记录</li>
        </ol>

        <h3>6.3 风险评估</h3>
        <p>点击<strong>风险评估</strong>按钮，AI综合评估客户整体健康风险等级（低/中/高），列出主要风险因素和改善建议。评估结果会自动保存。</p>

        <h3>6.4 短信发送</h3>
        <p>解读完成后可一键生成健康简报短信并发送给客户：</p>
        <ol>
          <li>点击<strong>生成短信</strong>，AI将解读内容精简为短信格式</li>
          <li>预览短信内容，可手动编辑</li>
          <li>点击<strong>发送短信</strong>，通过腾讯云短信平台发送</li>
          <li>系统记录发送历史，避免重复发送</li>
        </ol>
      </section>

      <section id="remark">
        <h2>七、消息提醒</h2>
        <h3>7.1 功能说明</h3>
        <p>消息提醒用于管理待办的随访任务。当电话随访未接通时，系统自动生成一条提醒消息，帮助健康管理师准时回拨。</p>

        <h3>7.2 手动创建提醒</h3>
        <p>点击<strong>新建提醒</strong>，选择客户，填写提醒标题、内容和截止时间。适用于自定义的随访备忘。</p>

        <h3>7.3 完成/删除</h3>
        <p>执行完随访后，点击<strong>完成</strong>按钮，消息自动消失。不需要的消息可点击<strong>删除</strong>。</p>

        <h3>7.4 自动提醒</h3>
        <p>系统定时扫描到达提醒时间的消息，在顶部菜单栏以数字角标提示未处理的消息数。点击可快速跳转到消息列表。</p>
      </section>

      <section id="knowledge">
        <h2>八、健康知识库</h2>
        <p>知识库用于沉淀健康科普文章、疾病知识、检查项目说明等内容。</p>
        <ul>
          <li><strong>分类管理：</strong>按知识类别组织内容（常见病、检查指南、健康饮食等）</li>
          <li><strong>富文本编辑：</strong>支持图文混排的知识文章编写</li>
          <li><strong>搜索：</strong>支持按标题、内容关键词检索知识</li>
          <li><strong>短信推送关联：</strong>随访时可选择相关知识文章作为短信内容推送给客户</li>
        </ul>
      </section>

      <section id="org">
        <h2>九、组织管理</h2>
        <h3>9.1 部门树</h3>
        <p>进入<strong>系统 → 组织架构</strong>，左侧为部门树结构。选中部门后右侧显示该部门成员列表。</p>

        <h3>9.2 添加部门</h3>
        <p>选中父部门 → 点击搜索框旁的<strong> + 按钮</strong> → 输入部门名称 → 确认。支持拖拽排序。</p>

        <h3>9.3 添加成员</h3>
        <p>点击<strong>添加成员</strong> → 填写姓名、手机号（同时作为登录账号）、选择部门 → 提交。默认密码为手机号后六位。</p>
        <p>批量导入：支持 Excel 批量导入成员，下载模板填写后上传。</p>

        <h3>9.4 角色管理</h3>
        <p>进入<strong>系统 → 角色管理</strong>，可为角色分配成员，控制其可见菜单和操作权限。系统预置 doctor（健康管理）和 sales（销售）两个演示角色。</p>
      </section>

      <section id="team">
        <h2>十、团队账号管理（我的团队）</h2>
        <p>为方便各业务负责人自主维护下属账号，系统提供<strong>分级团队管理</strong>功能。医生、销售负责人登录后可在 <strong>系统 → 我的团队</strong> 中直接增删改本团队子账号，无需管理员介入。</p>

        <h3>10.1 角色与权限模型</h3>
        <ul>
          <li><strong>团队管理员：</strong>doctor（医生）、sales（销售）演示账号为各自团队的管理员，拥有团队成员的增删改、重置密码、启用/禁用全部权限，同时保留健康/销售业务的查看权限。</li>
          <li><strong>团队成员（只读）：</strong>由管理员创建的子账号自动归属只读成员角色，仅能查看业务数据与本人记录，<strong>不能</strong>再创建或管理其他账号。</li>
          <li><strong>管理员（admin）：</strong>不受团队范围限制，可管理全部账号（走“系统 → 组织架构”）。</li>
        </ul>

        <h3>10.2 添加团队成员</h3>
        <p>进入<strong>系统 → 我的团队</strong> → 点击<strong>添加成员</strong> → 填写姓名、手机号（即登录账号）、选择启用状态 → 确认。新成员自动绑定当前管理员对应的只读角色，默认密码为手机号后六位。</p>

        <h3>10.3 管理成员</h3>
        <ul>
          <li><strong>编辑：</strong>修改成员姓名、手机号、启用状态。</li>
          <li><strong>重置密码：</strong>忘记密码时可一键重置为默认密码（手机号后六位）。</li>
          <li><strong>启用/禁用：</strong>禁用后该账号无法登录，数据保留。</li>
          <li><strong>删除：</strong>移除该团队成员。</li>
        </ul>
        <p>注：团队管理员只能管理<strong>本角色</strong>下的账号，无法越权操作其他团队的成员。</p>
      </section>

      <section id="reportLog">
        <h2>十一、报告调用记录</h2>
        <p>小程序每调用一次「体检异常指标趋势报告」接口，系统都会自动记下一条调用记录。管理员进入 <strong>健康管理 → 调用记录</strong> 即可查询，用于核对小程序一方是否成功拿到报告。</p>
        <p>该页面<strong>仅管理员可见</strong>；其他角色如需查看，由管理员在 <strong>系统 → 角色管理</strong> 中为其开通「小程序报告调用记录」权限。</p>

        <h3>11.1 记录内容</h3>
        <ul>
          <li><strong>调用时间：</strong>小程序一方发起请求的时间</li>
          <li><strong>客户姓名 / 身份证号：</strong>身份证号只显示脱敏后的号码；点击客户姓名可进入该客户的体检详情</li>
          <li><strong>结果：</strong>成功或失败；失败时「失败原因」列显示具体原因（如签名校验失败、历史体检次数不足）</li>
          <li><strong>送达状态：</strong>报告是否已完整发送给小程序一方</li>
          <li><strong>体检次数 / 文件大小 / 耗时：</strong>报告包含的体检次数、PDF 大小和生成耗时</li>
          <li><strong>来源 IP：</strong>发起调用的服务器地址</li>
        </ul>

        <h3>11.2 查询与筛选</h3>
        <ul>
          <li><strong>关键字：</strong>按客户姓名或身份证号搜索，回车或点击<strong>查询</strong></li>
          <li><strong>结果：</strong>只看成功或只看失败的调用</li>
          <li><strong>调用时间：</strong>选择日期范围</li>
        </ul>
        <p>选择结果或日期范围后列表自动刷新。点击<strong>重置</strong>清空全部条件。列表按调用时间由新到旧排列，可切换每页条数。</p>

        <h3>11.3 关于送达状态</h3>
        <p>报告生成后直接发送给小程序一方，系统<strong>不保存 PDF 文件</strong>，不占用服务器空间。「已送达」表示系统已把报告完整发出；「未送达」表示发送中途连接中断，小程序一方需要重新调用。</p>
      </section>

      <section id="faq">
        <h2>十二、常见问题</h2>
        <n-collapse>
          <n-collapse-item title="Q1: 为什么体检管理页面的数据变少了？" name="1">
            <p>检查筛选条件是否开启。点击筛选区域检查日期范围、年龄范围、风险评分范围是否限制了结果。关键词搜索框清空后回车刷新。如果仍无数据，检查同步日志确认体检数据是否成功拉取。</p>
          </n-collapse-item>
          <n-collapse-item title="Q2: 用户创建后登录失败怎么办？" name="2">
            <p>确认以下几点：(1) 用户名填的是手机号；(2) 密码是手机号后六位数字；(3) 该用户已被分配到某个角色（角色管理页面添加）；(4) 该用户在组织架构中的状态为"启用"。</p>
          </n-collapse-item>
          <n-collapse-item title="Q3: 随访规则评估没有匹配到客户？" name="3">
            <p>依次检查：(1) 随访规则是否已启用；(2) 规则中配置的"关注检查项"名称是否与实际体检项目名称一致（支持模糊匹配）；(3) 客户是否在规则的年龄范围内；(4) 客户是否在步骤间隔的冷却期内。</p>
          </n-collapse-item>
          <n-collapse-item title="Q4: AI解读失败或返回空结果？" name="4">
            <p>可能原因：(1) Dify API 服务不可用，检查 Dify 服务状态；(2) 客户体检项目数据为空或不完整；(3) API Key 已过期。请联系系统管理员检查配置。</p>
          </n-collapse-item>
          <n-collapse-item title="Q5: 短信发送失败怎么办？" name="5">
            <p>逐一排查：(1) 腾讯云短信服务是否欠费或额度用完；(2) 短信模板ID是否正确；(3) 客户手机号是否有效（非空、格式正确）；(4) 同一客户在冷却期内不会重复发送。</p>
          </n-collapse-item>
        </n-collapse>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
  import { ref } from 'vue';
  import { NCollapse, NCollapseItem, NMenu, NTable } from 'naive-ui';

  import type { MenuOption } from 'naive-ui';

  const activeSection = ref('overview');
  const contentRef = ref<HTMLElement>();

  const expandedKeys = ref(['overview-group', 'health-group', 'system-group', 'faq-group']);

  const menuOptions: MenuOption[] = [
    { label: '一、系统概述', key: 'overview', type: 'group', groupKey: 'overview-group' },
    { label: '二、快速入门', key: 'quickstart' },
    { label: '健康管理功能', key: 'health-group', type: 'group', groupKey: 'health-group' },
    { label: '三、体检管理', key: 'exam' },
    { label: '四、健康档案', key: 'archive' },
    { label: '五、随访管理', key: 'follow' },
    { label: '六、AI智能解读', key: 'ai' },
    { label: '七、消息提醒', key: 'remark' },
    { label: '八、健康知识库', key: 'knowledge' },
    { label: '系统管理功能', key: 'system-group', type: 'group', groupKey: 'system-group' },
    { label: '九、组织管理', key: 'org' },
    { label: '十、团队账号管理', key: 'team' },
    { label: '十一、报告调用记录', key: 'reportLog' },
    { label: '十二、常见问题', key: 'faq', type: 'group', groupKey: 'faq-group' },
  ];

  function scrollToSection(key: string) {
    activeSection.value = key;
    const el = document.getElementById(key);
    if (el && contentRef.value) {
      const container = contentRef.value;
      const offsetTop = el.offsetTop - container.offsetTop - 20;
      container.scrollTo({ top: offsetTop, behavior: 'smooth' });
    }
  }
</script>

<style lang="less" scoped>
  .help-manual {
    display: flex;
    height: calc(100vh - 64px);
    background: var(--body-color);
  }

  .help-sidebar {
    width: 220px;
    flex-shrink: 0;
    padding: 20px 12px;
    border-right: 1px solid var(--divider-color);
    overflow-y: auto;
    background: var(--base-color);
  }

  .help-content {
    flex: 1;
    overflow-y: auto;
    padding: 40px 56px;
    max-width: 920px;
  }

  .help-header {
    margin-bottom: 40px;
    h1 { font-size: 26px; font-weight: 700; color: var(--text-color-1); margin-bottom: 8px; }
  }

  .help-subtitle {
    font-size: 14px; color: var(--text-color-3);
  }

  section {
    margin-bottom: 48px;
    h2 { font-size: 20px; font-weight: 600; color: var(--text-color-1); margin-bottom: 20px; padding-bottom: 8px; border-bottom: 2px solid var(--primary-color); }
    h3 { font-size: 16px; font-weight: 600; color: var(--text-color-2); margin: 20px 0 10px; }
    p { font-size: 14px; line-height: 1.9; color: var(--text-color-2); margin-bottom: 10px; }
    ul, ol { margin: 6px 0 14px 20px;
      li { font-size: 14px; line-height: 2; color: var(--text-color-2); }
    }
  }
</style>
