package com.hadoop.manager.controller;

import com.hadoop.manager.dto.*;
import com.hadoop.manager.entity.*;
import com.hadoop.manager.mapper.*;
import com.hadoop.manager.service.CacheService;
import com.hadoop.manager.util.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final ClusterComponentInstanceMapper instanceMapper;
    private final ClusterHostMapper hostMapper;
    private final AlertRuleMapper alertRuleMapper;
    private final AlertRecordMapper alertRecordMapper;
    private final MonitorMetricsRealtimeMapper metricsMapper;
    private final CacheService cache;

    @GetMapping("/overview")
    public ApiResponse<ClusterOverviewDTO> overview() {
        ClusterOverviewDTO dto = cache.get("dashboard:overview");
        if (dto == null) {
            dto = new ClusterOverviewDTO();
            List<ClusterComponentInstance> all = instanceMapper.selectList(null);
            dto.setTotalComponents(all.size());
            dto.setRunningComponents((int) all.stream().filter(c -> "RUNNING".equals(c.getStatus())).count());
            dto.setStoppedComponents(dto.getTotalComponents() - dto.getRunningComponents());
            dto.setHostCount(hostMapper.selectCount(null).intValue());
            dto.setAlertRuleCount(alertRuleMapper.selectCount(null).intValue());
            dto.setFiringAlertCount((int) alertRecordMapper.selectList(null).stream()
                    .filter(r -> "FIRING".equals(r.getStatus())).count());
            dto.setHealthStatus(dto.getRunningComponents() >= dto.getTotalComponents() * 0.8 ? "HEALTHY" : "DEGRADED");
            cache.put("dashboard:overview", dto, 10);
        }
        return ApiResponse.success(dto);
    }

    @GetMapping("/components")
    public ApiResponse<List<ComponentStatusDTO>> components() {
        List<ClusterComponentInstance> all = instanceMapper.selectListWithHost();
        List<ComponentStatusDTO> list = all.stream().map(c -> {
            ComponentStatusDTO d = new ComponentStatusDTO();
            d.setId(c.getId());
            d.setComponentType(c.getComponentType());
            d.setInstanceName(c.getInstanceName());
            d.setStatus(c.getStatus());
            d.setHostName(c.getHostName());
            d.setIpAddress(c.getIpAddress());
            d.setServicePort(c.getServicePort());
            return d;
        }).collect(Collectors.toList());
        return ApiResponse.success(list);
    }

    @GetMapping("/hosts")
    public ApiResponse<List<HostMetricsDTO>> hosts() {
        List<ClusterHost> hosts = hostMapper.selectAllOnline();
        List<MonitorMetricsRealtime> metrics = metricsMapper.selectLatestGroupByKey(LocalDateTime.now().minusSeconds(120));
        Map<Long, Map<String, Double>> mm = new HashMap<>();
        for (MonitorMetricsRealtime m : metrics) {
            if (m.getHostId() == null) continue;
            mm.computeIfAbsent(m.getHostId(), k -> new HashMap<>()).put(m.getMetricKey(), m.getMetricValue());
        }
        List<HostMetricsDTO> result = new ArrayList<>();
        for (ClusterHost h : hosts) {
            HostMetricsDTO d = new HostMetricsDTO();
            Map<String, Double> m = mm.getOrDefault(h.getId(), new HashMap<>());
            d.setId(h.getId());
            d.setHostName(h.getHostName());
            d.setIpAddress(h.getIpAddress());
            d.setStatus(h.getStatus());
            d.setCpuUsage(m.getOrDefault("cpu_usage", 0.0));
            d.setMemUsage(m.getOrDefault("mem_usage", 0.0));
            d.setDiskUsage(m.getOrDefault("disk_usage_pct", 0.0));
            d.setCpuCores(m.getOrDefault("cpu_cores", 0.0).intValue());
            d.setMemTotalGb(m.getOrDefault("mem_total_gb", 0.0));
            d.setDiskReadRate(m.getOrDefault("disk_read_rate_mb", 0.0));
            d.setDiskWriteRate(m.getOrDefault("disk_write_rate_mb", 0.0));
            result.add(d);
        }
        return ApiResponse.success(result);
    }

    @GetMapping("/metrics-history")
    public ApiResponse<List<Map<String, Object>>> metricsHistory(
            @RequestParam String metricKey,
            @RequestParam(defaultValue = "60") int minutes) {
        List<MonitorMetricsRealtime> metrics = metricsMapper.selectLatestByKey(metricKey,
                LocalDateTime.now().minusMinutes(minutes), 500);
        List<Map<String, Object>> result = new ArrayList<>();
        // 按 host_id 分组
        Map<Long, List<MonitorMetricsRealtime>> byHost = metrics.stream()
                .filter(m -> m.getHostId() != null)
                .collect(Collectors.groupingBy(MonitorMetricsRealtime::getHostId));
        for (Map.Entry<Long, List<MonitorMetricsRealtime>> entry : byHost.entrySet()) {
            ClusterHost host = hostMapper.selectById(entry.getKey());
            String hostName = host != null ? host.getHostName() : "host-" + entry.getKey();
            for (MonitorMetricsRealtime m : entry.getValue()) {
                Map<String, Object> point = new HashMap<>();
                point.put("host", hostName);
                point.put("value", m.getMetricValue());
                point.put("time", m.getCollectedAt().toString());
                result.add(point);
            }
        }
        return ApiResponse.success(result);
    }
}
