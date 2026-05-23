package com.hadoop.manager.controller;

import com.hadoop.manager.entity.ClusterComponentInstance;
import com.hadoop.manager.entity.ClusterHost;
import com.hadoop.manager.entity.MonitorMetricsRealtime;
import com.hadoop.manager.mapper.ClusterComponentInstanceMapper;
import com.hadoop.manager.mapper.ClusterHostMapper;
import com.hadoop.manager.mapper.MonitorMetricsRealtimeMapper;
import com.hadoop.manager.service.ComponentMonitorService;
import com.hadoop.manager.util.ApiResponse;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MonitorController {

    private final ComponentMonitorService componentMonitorService;
    private final ClusterComponentInstanceMapper instanceMapper;
    private final ClusterHostMapper hostMapper;
    private final MonitorMetricsRealtimeMapper metricsMapper;

    @GetMapping("/components")
    public ApiResponse<List<ClusterComponentInstance>> listComponents() {
        return ApiResponse.success(instanceMapper.selectListWithHost());
    }

    @PostMapping("/components/{id}/start")
    public ApiResponse<Void> startComponent(@PathVariable Long id) {
        boolean ok = componentMonitorService.startComponent(id);
        return ok ? ApiResponse.success(null) : ApiResponse.error("启动失败");
    }

    @PostMapping("/components/{id}/stop")
    public ApiResponse<Void> stopComponent(@PathVariable Long id) {
        boolean ok = componentMonitorService.stopComponent(id);
        return ok ? ApiResponse.success(null) : ApiResponse.error("停止失败");
    }

    @PostMapping("/components/{id}/restart")
    public ApiResponse<Void> restartComponent(@PathVariable Long id) {
        boolean ok = componentMonitorService.restartComponent(id);
        return ok ? ApiResponse.success(null) : ApiResponse.error("重启失败");
    }

    /**
     * 主机列表（含实时指标）
     * 从 cluster_host 表获取主机信息，再从 monitor_metrics_realtime 获取最新指标
     */
    @GetMapping("/monitor/hosts")
    public ApiResponse<List<HostMetricsDTO>> listHosts() {
        List<ClusterHost> hosts = hostMapper.selectAllOnline();
        // 获取最近 30 秒内的所有指标
        List<MonitorMetricsRealtime> metrics = metricsMapper.selectLatestGroupByKey(
                LocalDateTime.now().minusSeconds(60));
        // 按 host_id 分组
        Map<Long, Map<String, Double>> metricsByHost = new HashMap<>();
        for (MonitorMetricsRealtime m : metrics) {
            Long hostId = m.getHostId();
            if (hostId == null) continue;
            metricsByHost.computeIfAbsent(hostId, k -> new HashMap<>())
                    .put(m.getMetricKey(), m.getMetricValue());
        }

        List<HostMetricsDTO> result = new ArrayList<>();
        for (ClusterHost h : hosts) {
            HostMetricsDTO dto = new HostMetricsDTO();
            dto.setId(h.getId());
            dto.setHostName(h.getHostName());
            dto.setIpAddress(h.getIpAddress());
            dto.setStatus(h.getStatus());

            Map<String, Double> hostMetrics = metricsByHost.getOrDefault(h.getId(), new HashMap<>());
            dto.setCpuUsage(hostMetrics.getOrDefault("cpu_usage", 0.0));
            dto.setMemUsage(hostMetrics.getOrDefault("mem_usage", 0.0));
            dto.setDiskUsage(hostMetrics.getOrDefault("disk_usage_pct", 0.0));
            dto.setCpuCores(hostMetrics.get("cpu_cores") != null ? hostMetrics.get("cpu_cores").intValue() : 0);
            dto.setMemTotalGb(hostMetrics.getOrDefault("mem_total_gb", 0.0));
            dto.setDiskReadRate(hostMetrics.getOrDefault("disk_read_rate_mb", 0.0));
            dto.setDiskWriteRate(hostMetrics.getOrDefault("disk_write_rate_mb", 0.0));
            dto.setNetworkRx("--");
            dto.setNetworkTx("--");
            result.add(dto);
        }
        return ApiResponse.success(result);
    }

    @GetMapping("/monitor/metrics")
    public ApiResponse<List<MonitorMetricsRealtime>> latestMetrics(
            @RequestParam(defaultValue = "cpu_usage") String metricKey,
            @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.success(metricsMapper.selectLatestByKey(metricKey,
                LocalDateTime.now().minusMinutes(10), limit));
    }

    @Data
    public static class HostMetricsDTO {
        private Long id;
        private String hostName;
        private String ipAddress;
        private String status;
        private Double cpuUsage;
        private Double memUsage;
        private Double diskUsage;
        private Integer cpuCores;
        private Double memTotalGb;
        private Double diskReadRate;
        private Double diskWriteRate;
        private String networkRx;
        private String networkTx;
    }
}
