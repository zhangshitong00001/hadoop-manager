package com.hadoop.manager.service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hadoop.manager.entity.*;
import com.hadoop.manager.mapper.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlertScheduleTask {

    private final AlertRuleMapper alertRuleMapper;
    private final AlertRecordMapper alertRecordMapper;
    private final MonitorMetricsRealtimeMapper metricsMapper;
    private final ClusterHostMapper hostMapper;
    private final ClusterComponentInstanceMapper instanceMapper;
    private final ComponentMonitorService componentMonitorService;
    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:noreply@hadoop.com}")
    private String mailFrom;

    private final Map<String, FiringAlert> firingAlerts = new HashMap<>();
    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .build();

    @PostConstruct
    public void init() {
        log.info("AlertScheduleTask initialized");
    }

    @Scheduled(fixedDelayString = "${hadoop.cluster.alert.check-interval:30000}")
    public void checkThresholdAlerts() {
        long startTime = System.currentTimeMillis();

        try {
            List<AlertRule> rules = alertRuleMapper.selectList(
                    new LambdaQueryWrapper<AlertRule>()
                            .eq(AlertRule::getEnabled, 1));

            if (rules.isEmpty()) return;

            Map<String, Map<Long, MonitorMetricsRealtime>> latestMetrics = fetchLatestMetrics(rules);

            for (AlertRule rule : rules) {
                matchRule(rule, latestMetrics);
            }

        } catch (Exception e) {
            log.error("Threshold alert check failed", e);
        }
    }

    private Map<String, Map<Long, MonitorMetricsRealtime>> fetchLatestMetrics(List<AlertRule> rules) {
        Set<String> metricKeys = rules.stream()
                .map(AlertRule::getMetricKey)
                .collect(Collectors.toSet());

        Map<String, Map<Long, MonitorMetricsRealtime>> result = new HashMap<>();

        for (String metricKey : metricKeys) {
            List<MonitorMetricsRealtime> records = metricsMapper.selectLatestByKey(
                    metricKey, LocalDateTime.now().minusMinutes(5), 100);

            Map<Long, MonitorMetricsRealtime> byHost = new HashMap<>();
            for (MonitorMetricsRealtime record : records) {
                Long hostId = record.getHostId();
                if (!byHost.containsKey(hostId) ||
                        record.getCollectedAt().isAfter(byHost.get(hostId).getCollectedAt())) {
                    byHost.put(hostId, record);
                }
            }
            result.put(metricKey, byHost);
        }

        return result;
    }

    private void matchRule(AlertRule rule, Map<String, Map<Long, MonitorMetricsRealtime>> latestMetrics) {
        String metricKey = rule.getMetricKey();
        Map<Long, MonitorMetricsRealtime> hostMetrics = latestMetrics.get(metricKey);
        if (hostMetrics == null || hostMetrics.isEmpty()) return;

        List<Long> targetHostIds;
        if (rule.getTargetHostId() != null) {
            targetHostIds = Collections.singletonList(rule.getTargetHostId());
        } else {
            targetHostIds = new ArrayList<>(hostMetrics.keySet());
        }

        for (Long hostId : targetHostIds) {
            MonitorMetricsRealtime metric = hostMetrics.get(hostId);
            if (metric == null) continue;

            double currentValue = metric.getMetricValue();
            boolean triggered = compareValue(currentValue, rule.getThreshold(), rule.getComparator());

            String alertKey = rule.getId() + ":" + hostId + ":" +
                    (rule.getTargetInstanceId() != null ? rule.getTargetInstanceId() : "");

            if (triggered) {
                FiringAlert existing = firingAlerts.get(alertKey);
                if (existing != null) {
                    existing.setLastTriggerTime(LocalDateTime.now());
                } else {
                    Duration sustained = checkSustainedDuration(rule, hostId);
                    if (sustained.getSeconds() >= rule.getDurationSeconds()) {
                        fireAlert(rule, metric, hostId, currentValue);
                    }
                }
            } else {
                FiringAlert existing = firingAlerts.remove(alertKey);
                if (existing != null) {
                    resolveAlert(existing.getRecordId(), currentValue);
                }
            }
        }
    }

    private Duration checkSustainedDuration(AlertRule rule, Long hostId) {
        List<MonitorMetricsRealtime> recent = metricsMapper.selectLatestByKey(
                rule.getMetricKey(),
                LocalDateTime.now().minusMinutes(10),
                50);

        List<MonitorMetricsRealtime> hostRecords = recent.stream()
                .filter(m -> Objects.equals(m.getHostId(), hostId))
                .sorted(Comparator.comparing(MonitorMetricsRealtime::getCollectedAt).reversed())
                .collect(Collectors.toList());

        if (hostRecords.isEmpty()) return Duration.ZERO;

        Duration total = Duration.ZERO;
        for (MonitorMetricsRealtime r : hostRecords) {
            if (compareValue(r.getMetricValue(), rule.getThreshold(), rule.getComparator())) {
                total = total.plus(Duration.between(r.getCollectedAt(), LocalDateTime.now())).abs();
            } else {
                break;
            }
        }
        return total;
    }

    //@Scheduled(fixedDelayString = "${hadoop.cluster.alert.component-check-interval:15000}")
    public void checkComponentStatusChanges() {
        try {
            List<ComponentMonitorService.StatusChange> changes = componentMonitorService.checkAllInstances();

            for (ComponentMonitorService.StatusChange change : changes) {
                if ("RUNNING".equals(change.getOldStatus())
                        && !"RUNNING".equals(change.getNewStatus())) {
                    createComponentAlert(change, "COMPONENT_DOWN");
                } else if (!"RUNNING".equals(change.getOldStatus())
                        && "RUNNING".equals(change.getNewStatus())) {
                    resolveComponentAlert(change);
                }
            }

            if (!changes.isEmpty()) {
                log.info("Component status changes detected: {} instances changed", changes.size());
            }

        } catch (Exception e) {
            log.error("Component status check failed", e);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    protected void fireAlert(AlertRule rule, MonitorMetricsRealtime metric, Long hostId, double value) {
        ClusterHost host = hostId != null ? hostMapper.selectById(hostId) : null;

        AlertRecord record = new AlertRecord();
        record.setRuleId(rule.getId());
        record.setRuleName(rule.getRuleName());
        record.setLevel(rule.getLevel());
        record.setMetricKey(rule.getMetricKey());
        record.setTriggerValue(Math.round(value * 100.0) / 100.0);
        record.setThreshold(rule.getThreshold());
        record.setTargetHostId(hostId);
        record.setTargetHostIp(host != null ? host.getIpAddress() : null);
        record.setTargetInstanceId(rule.getTargetInstanceId());
        record.setDescription(String.format("%s: %s = %.2f %s, 阈值: %.2f",
                rule.getRuleName(), rule.getMetricKey(), value, metric.getMetricUnit(), rule.getThreshold()));
        record.setStatus("FIRING");
        record.setFiredAt(LocalDateTime.now());
        alertRecordMapper.insert(record);

        String alertKey = rule.getId() + ":" + hostId + ":" +
                (rule.getTargetInstanceId() != null ? rule.getTargetInstanceId() : "");
        firingAlerts.put(alertKey, new FiringAlert(record.getId(), LocalDateTime.now()));

        log.warn("ALERT FIRED: {} (value={}, threshold={}, host={})",
                rule.getRuleName(), value, rule.getThreshold(),
                host != null ? host.getIpAddress() : "ALL");

        sendAlertNotification(record, rule);
    }

    @Transactional(rollbackFor = Exception.class)
    protected void resolveAlert(Long recordId, double resolvedValue) {
        AlertRecord record = alertRecordMapper.selectById(recordId);
        if (record == null || "RESOLVED".equals(record.getStatus())) return;

        record.setStatus("RESOLVED");
        record.setResolvedAt(LocalDateTime.now());
        record.setResolvedValue(Math.round(resolvedValue * 100.0) / 100.0);
        alertRecordMapper.updateById(record);

        log.info("ALERT RESOLVED: {} (value={})", record.getRuleName(), resolvedValue);
        sendRecoveryNotification(record);
    }

    private void createComponentAlert(ComponentMonitorService.StatusChange change, String type) {
        ClusterComponentInstance instance = instanceMapper.selectById(change.getInstanceId());

        AlertRecord record = new AlertRecord();
        record.setRuleId(0L);
        record.setRuleName(String.format("组件[%s] %s", change.getInstanceName(),
                "COMPONENT_DOWN".equals(type) ? "已下线" : "已上线"));
        record.setLevel("CRITICAL");
        record.setMetricKey("component_status");
        record.setTriggerValue(0.0);
        record.setThreshold(0.0);
        record.setTargetInstanceId(change.getInstanceId());
        record.setDescription(String.format("组件 %s (%s) 状态从 %s 变为 %s",
                change.getInstanceName(), change.getComponentType(),
                change.getOldStatus(), change.getNewStatus()));
        record.setStatus("FIRING");
        record.setFiredAt(LocalDateTime.now());
        alertRecordMapper.insert(record);

        log.warn("COMPONENT DOWN: {} ({}), old={} new={}",
                change.getInstanceName(), change.getComponentType(),
                change.getOldStatus(), change.getNewStatus());

        sendSimpleNotification(record);
    }

    private void resolveComponentAlert(ComponentMonitorService.StatusChange change) {
        List<AlertRecord> firingRecords = alertRecordMapper.selectList(
                new LambdaQueryWrapper<AlertRecord>()
                        .eq(AlertRecord::getTargetInstanceId, change.getInstanceId())
                        .eq(AlertRecord::getStatus, "FIRING")
                        .eq(AlertRecord::getMetricKey, "component_status"));

        for (AlertRecord record : firingRecords) {
            record.setStatus("RESOLVED");
            record.setResolvedAt(LocalDateTime.now());
            record.setResolvedValue(1.0);
            alertRecordMapper.updateById(record);
            log.info("COMPONENT RECOVERED: {} now {}", change.getInstanceName(), change.getNewStatus());
        }
    }

    private void sendAlertNotification(AlertRecord record, AlertRule rule) {
        String channelsStr = rule.getNotifyChannels();
        if (channelsStr == null || channelsStr.isEmpty()) return;

        List<String> channels;
        try {
            channels = JSON.parseArray(channelsStr, String.class);
        } catch (Exception e) {
            log.warn("Failed to parse notify channels: {}", channelsStr);
            return;
        }

        if (channels.contains("EMAIL")) {
            sendEmail(rule, record, false);
        }
        if (channels.contains("DINGTALK") && rule.getNotifyWebhookUrl() != null) {
            sendDingTalk(rule.getNotifyWebhookUrl(), record, false);
        }
    }

    private void sendRecoveryNotification(AlertRecord record) {
        AlertRule rule = alertRuleMapper.selectById(record.getRuleId());
        if (rule == null) return;

        String channelsStr = rule.getNotifyChannels();
        if (channelsStr == null || channelsStr.isEmpty()) return;

        List<String> channels;
        try {
            channels = JSON.parseArray(channelsStr, String.class);
        } catch (Exception e) {
            return;
        }

        if (channels.contains("EMAIL")) {
            sendEmail(rule, record, true);
        }
        if (channels.contains("DINGTALK") && rule.getNotifyWebhookUrl() != null) {
            sendDingTalk(rule.getNotifyWebhookUrl(), record, true);
        }
    }

    private void sendSimpleNotification(AlertRecord record) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo("admin@corp.com");
        message.setSubject("[Hadoop集群] 组件状态变更");
        message.setText(record.getDescription());
        try {
            mailSender.send(message);
        } catch (Exception e) {
            log.error("Failed to send simple email: {}", e.getMessage());
        }
    }

    private void sendEmail(AlertRule rule, AlertRecord record, boolean isRecovery) {
        if (rule.getNotifyEmails() == null) return;

        List<String> emails;
        try {
            emails = JSON.parseArray(rule.getNotifyEmails(), String.class);
        } catch (Exception e) {
            log.warn("Failed to parse notify emails: {}", rule.getNotifyEmails());
            return;
        }

        String subject = isRecovery
                ? "[Hadoop集群] 告警恢复: " + record.getRuleName()
                : "[Hadoop集群] 告警触发: " + record.getRuleName();

        String content = String.format(
                "========== Hadoop 集群告警 ==========\n\n" +
                        "规则名称: %s\n" +
                        "告警级别: %s\n" +
                        "指标: %s\n" +
                        "当前值: %.2f\n" +
                        "阈值: %.2f\n" +
                        "主机: %s\n" +
                        "触发时间: %s\n" +
                        "状态: %s\n\n" +
                        "详情: %s\n",
                record.getRuleName(), record.getLevel(),
                record.getMetricKey(), record.getTriggerValue(),
                record.getThreshold(), record.getTargetHostIp() != null ? record.getTargetHostIp() : "ALL",
                record.getFiredAt(),
                isRecovery ? "✅ 已恢复" : "❌ 告警中",
                record.getDescription()
        );

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(emails.toArray(new String[0]));
        message.setSubject(subject);
        message.setText(content);

        try {
            mailSender.send(message);
            log.info("Alert email sent to {}, subject={}", emails, subject);
        } catch (Exception e) {
            log.error("Failed to send alert email: {}", e.getMessage());
        }
    }

    private void sendDingTalk(String webhookUrl, AlertRecord record, boolean isRecovery) {
        try {
            String title = isRecovery ? "✅ 告警恢复: " : "❌ 告警触发: ";
            title += record.getRuleName();

            String markdown = String.format(
                    "### %s\n\n" +
                            "- **级别**: %s\n" +
                            "- **指标**: %s\n" +
                            "- **当前值**: %.2f\n" +
                            "- **阈值**: %.2f\n" +
                            "- **主机**: %s\n" +
                            "- **时间**: %s\n" +
                            "- **详情**: %s\n",
                    title, record.getLevel(), record.getMetricKey(),
                    record.getTriggerValue(), record.getThreshold(),
                    record.getTargetHostIp() != null ? record.getTargetHostIp() : "ALL",
                    record.getFiredAt(), record.getDescription()
            );

            JSONObject msg = new JSONObject();
            msg.put("msgtype", "markdown");
            JSONObject md = new JSONObject();
            md.put("title", title);
            md.put("text", markdown);
            msg.put("markdown", md);

            Request request = new Request.Builder()
                    .url(webhookUrl)
                    .post(RequestBody.create(
                            okhttp3.MediaType.parse("application/json; charset=utf-8"),
                            msg.toJSONString()))
                    .build();

            httpClient.newCall(request).execute().close();

            log.info("DingTalk alert sent: {}", title);

        } catch (Exception e) {
            log.error("Failed to send DingTalk alert: {}", e.getMessage());
        }
    }

    private boolean compareValue(double current, double threshold, String comparator) {
        if (comparator == null) return false;
        switch (comparator.toUpperCase()) {
            case "GREATER_THAN": case "GT": return current > threshold;
            case "LESS_THAN":    case "LT": return current < threshold;
            case "GREATER_EQUAL":case "GE": return current >= threshold;
            case "LESS_EQUAL":   case "LE": return current <= threshold;
            case "EQUAL":        case "EQ": return Math.abs(current - threshold) < 0.001;
            case "NOT_EQUAL":    case "NE": return Math.abs(current - threshold) >= 0.001;
            default: return false;
        }
    }

    @Data
    @AllArgsConstructor
    private static class FiringAlert {
        private Long recordId;
        private LocalDateTime lastTriggerTime;
    }
}
