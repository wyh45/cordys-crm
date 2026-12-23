package cn.cordys.crm.health.job;

import cn.cordys.common.constants.TopicConstants;
import cn.cordys.common.redis.MessagePublisher;
import cn.cordys.context.OrganizationContext;
import cn.cordys.common.uid.IDGenerator;
import cn.cordys.common.util.JSON;
import cn.cordys.crm.health.domain.HealthRemark;
import cn.cordys.crm.system.domain.Notification;
import cn.cordys.crm.system.domain.OrganizationUser;
import cn.cordys.crm.system.notice.dto.NoticeRedisMessage;
import cn.cordys.mybatis.BaseMapper;
import cn.cordys.quartz.anno.QuartzScheduled;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class HealthRemarkRemindJob {

    private static final String USER_PREFIX = "msg_user:";
    private static final String MSG_PREFIX = "msg_content:";
    private static final String USER_READ_PREFIX = "user_read:";

    @Resource
    private BaseMapper<HealthRemark> remarkMapper;
    @Resource
    private BaseMapper<Notification> notificationBaseMapper;
    @Resource
    private BaseMapper<OrganizationUser> orgUserMapper;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private MessagePublisher messagePublisher;

    @QuartzScheduled(cron = "0 * * * * ?")
    public void scan() {
        try {
            HealthRemark example = new HealthRemark();
            example.setStatus("PENDING");
            List<HealthRemark> list = remarkMapper.select(example);
            long now = System.currentTimeMillis();
            for (HealthRemark r : list) {
                if (r.getRemindTime() == null || r.getRemindTime() > now) {
                    continue;
                }
                if (r.getCreateUser() == null || r.getCreateUser().isBlank()) {
                    continue;
                }
                if (sendRemind(r, now)) {
                    r.setStatus("REMINDED");
                    r.setUpdateTime(now);
                    remarkMapper.updateById(r);
                }
            }
        } catch (Exception e) {
            log.error("健康备注提醒扫描异常: ", e);
        }
    }

    private boolean sendRemind(HealthRemark r, long now) {
        String orgId = resolveOrgId(r);
        if (orgId == null) {
            log.warn("健康备注提醒跳过（无组织归属）: id={}, createUser={}", r.getId(), r.getCreateUser());
            return false;
        }
        String id = IDGenerator.nextStr();
        Notification n = new Notification();
        n.setId(id);
        n.setSubject("健康备注提醒：" + (r.getTitle() == null ? "" : r.getTitle()));
        n.setOrganizationId(orgId);
        n.setOperator(r.getCreateUser());
        n.setOperation("HEALTH_REMARK_REMIND");
        n.setResourceType("HEALTH");
        n.setResourceId(r.getCustomerId());
        n.setResourceName(r.getTitle());
        n.setType("SYSTEM_NOTICE");
        n.setStatus("UNREAD");
        n.setCreateTime(now);
        n.setReceiver(r.getCreateUser());
        n.setContent((r.getContent() == null ? "" : r.getContent()).getBytes());
        n.setCreateUser(r.getCreateUser());
        n.setUpdateUser(r.getCreateUser());
        n.setUpdateTime(now);
        notificationBaseMapper.insert(n);

        String messageText = JSON.toJSONString(n);
        String uid = r.getCreateUser();
        stringRedisTemplate.opsForZSet().add(USER_PREFIX + uid, id, now);
        stringRedisTemplate.opsForValue().set(MSG_PREFIX + id, messageText);
        stringRedisTemplate.opsForValue().set(USER_READ_PREFIX + uid, "False");

        NoticeRedisMessage msg = new NoticeRedisMessage();
        msg.setMessage(uid);
        msg.setNoticeType("SYSTEM_NOTICE");
        messagePublisher.publish(TopicConstants.SSE_TOPIC, JSON.toJSONString(msg));
        return true;
    }

    private String resolveOrgId(HealthRemark r) {
        if (r.getOrganizationId() != null && !r.getOrganizationId().isBlank()) {
            return r.getOrganizationId();
        }
        String userId = r.getCreateUser();
        if (userId != null && !userId.isBlank()) {
            OrganizationUser example = new OrganizationUser();
            example.setUserId(userId);
            List<OrganizationUser> orgUsers = orgUserMapper.select(example);
            if (orgUsers != null && !orgUsers.isEmpty()) {
                return orgUsers.get(0).getOrganizationId();
            }
        }
        return OrganizationContext.DEFAULT_ORGANIZATION_ID;
    }
}
