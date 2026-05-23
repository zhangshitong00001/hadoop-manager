package com.hadoop.manager.service;

import com.hadoop.manager.entity.*;
import com.hadoop.manager.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 集群监控服务 — 聚合所有监控数据，提供完整的集群视图
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClusterMonitorService {

    private final ClusterHostMapper hostMapper;
    private final ClusterComponentInstanceMapper instanceMapper;
    private final MonitorMetricsRealtimeMapper metricsMapper;
    private final AlertRecordMapper alertRecordMapper;
    private final AlertRuleMapper alertRuleMapper;

    /**
     * 获取集群健康摘要
     */
    public ClusterHealth getHealth() {
        List<ClusterComponentInstance> all = instanceMapper.selectList(null);
        long running = all.stream().filter(c -> "RUNNING".equals(c.getStatus())).count();
        long stopped = all.size() - running;

        ClusterHealth h = new ClusterHealth();
        h.setHealthStatus(running >= all.size() * 0.8 ? "HEALTHY" : "DEGRADED");
        h.setTotalComponents(all.size());
        h.setRunningComponents((int) running);
        h.setStoppedComponents((int) stopped);
        return h;
    }

    /**
     * 获取主机列表（含实时指标）
     */
    public List<HostWithMetrics> getHostsWithMetrics() {
        List<ClusterHost> hosts = hostMapper.selectAllOnline();
        List<MonitorMetricsRealtime> metrics = metricsMapper.selectLatestGroupByKey(
                LocalDateTime.now().minusSeconds(120));

        // metrics按 host_id 分组
        Map<Long, Map<String, Double>> metricsMap = new HashMap<>();
        for (MonitorMetricsRealtime m : metrics) {
            if (m.getHostId() == null) continue;
            metricsMap.computeIfAbsent(m.getHostId(), k -> new HashMap<>())
                    .put(m.getMetricKey(), m.getMetricValue());
        }

        List<HostWithMetrics> result = new ArrayList<>();
        for (ClusterHost h : hosts) {
            HostWithMetrics dto = new HostWithMetrics();
            dto.setId(h.getId());
            dto.setHostName(h.getHostName());
            dto.setIpAddress(h.getIpAddress());
            dto.setOsType(h.getOsType());
            dto.setCpuCores(h.getCpuCores());
            dto.setMemoryGb(h.getMemoryGb());
            dto.setDiskGb(h.getDiskGb());
            dto.setStatus(h.getStatus());

            Map<String, Double> m = metricsMap.getOrDefault(h.getId(), new HashMap<>());
            dto.setCpuUsage(m.getOrDefault("cpu_usage", 0.0));
            dto.setMemUsage(m.getOrDefault("mem_usage", 0.0));
            dto.setDiskUsage(m.getOrDefault("disk_usage_pct", 0.0));
            dto.setMemTotalGb(m.getOrDefault("mem_total_gb", 0.0));
            dto.setDiskReadRate(m.getOrDefault("disk_read_rate_mb", 0.0));
            dto.setDiskWriteRate(m.getOrDefault("disk_write_rate_mb", 0.0));
            result.add(dto);
        }
        return result;
    }

    /**
     * 获取告警统计
     */
    public AlertStats getAlertStats() {
        List<AlertRecord> records = alertRecordMapper.selectList(null);
        AlertStats s = new AlertStats();
        s.setTotal(records.size());
        s.setFiring((int) records.stream().filter(r -> "FIRING".equals(r.getStatus())).count());
        s.setAcknowledged((int) records.stream().filter(r -> "ACKNOWLEDGED".equals(r.getStatus())).count());
        s.setResolved((int) records.stream().filter(r -> "RESOLVED".equals(r.getStatus())).count());

        Map<String, Long> byLevel = records.stream()
                .filter(r -> "FIRING".equals(r.getStatus()))
                .collect(Collectors.groupingBy(AlertRecord::getLevel, Collectors.counting()));
        s.setCriticalCount(byLevel.getOrDefault("CRITICAL", 0L).intValue());
        s.setWarningCount(byLevel.getOrDefault("WARNING", 0L).intValue());
        s.setInfoCount(byLevel.getOrDefault("INFO", 0L).intValue());
        return s;
    }

    @lombok.Data
    public static class ClusterHealth {
        private String healthStatus;
        private int totalComponents;
        private int runningComponents;
        private int stoppedComponents;
    }

    @lombok.Data
    public static class HostWithMetrics {
        private Long id;
        private String hostName;
        private String ipAddress;
        private String osType;
        private Integer cpuCores;
        private Double memoryGb;
        private Double diskGb;
        private String status;
        private Double cpuUsage;
        private Double memUsage;
        private Double diskUsage;
        private Double memTotalGb;
        private Double diskReadRate;
        private Double diskWriteRate;
    }

    @lombok.Data
    public static class AlertStats {
        private int total;
        private int firing;
        private int acknowledged;
        private int resolved;
        private int criticalCount;
        private int warningCount;
        private int infoCount;
    }
}
