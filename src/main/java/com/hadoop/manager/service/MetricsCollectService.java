package com.hadoop.manager.service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hadoop.manager.entity.ClusterComponentInstance;
import com.hadoop.manager.entity.ClusterHost;
import com.hadoop.manager.entity.MonitorMetricsRealtime;
import com.hadoop.manager.mapper.ClusterComponentInstanceMapper;
import com.hadoop.manager.mapper.ClusterHostMapper;
import com.hadoop.manager.mapper.MonitorMetricsRealtimeMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class MetricsCollectService {

    private final ClusterComponentInstanceMapper instanceMapper;
    private final ClusterHostMapper hostMapper;
    private final MonitorMetricsRealtimeMapper metricsMapper;

    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build();

    private final Map<String, PreviousCounter> prevCounters = new HashMap<>();

    @PostConstruct
    public void init() {
        log.info("MetricsCollectService initialized");
    }

    public List<MonitorMetricsRealtime> collectHdfsMetrics(ClusterComponentInstance namenodeInstance) {
        List<MonitorMetricsRealtime> metrics = new ArrayList<>();
        ClusterHost host = hostMapper.selectById(namenodeInstance.getHostId());
        if (host == null) return metrics;

        int jmxPort = (namenodeInstance.getJmxPort() != null) ? namenodeInstance.getJmxPort() : 9870;
        boolean useHttps = namenodeInstance.getJmxHttps() != null && namenodeInstance.getJmxHttps() == 1;
        String protocol = useHttps ? "https" : "http";

        String jmxUrl = String.format("%s://%s:%d/jmx?qry=Hadoop:service=NameNode,name=FSNamesystem",
                protocol, host.getIpAddress(), jmxPort);

        try {
            String json = httpGet(jmxUrl);
            JSONObject root = JSON.parseObject(json);
            JSONArray beans = root.getJSONArray("beans");

            if (beans != null && !beans.isEmpty()) {
                JSONObject bean = beans.getJSONObject(0);
                LocalDateTime now = LocalDateTime.now();

                long totalReadOps = bean.getLongValue("TotalReadOps");
                long totalWriteOps = bean.getLongValue("TotalWriteOps");
                long capacityTotal = bean.getLongValue("CapacityTotal");
                long capacityRemaining = bean.getLongValue("CapacityRemaining");
                long capacityUsed = bean.getLongValue("CapacityUsed");
                long numLiveDataNodes = bean.getLongValue("NumLiveDataNodes");
                long numDeadDataNodes = bean.getLongValue("NumDeadDataNodes");

                PreviousCounter prev = prevCounters.get("hdfs_ops_" + namenodeInstance.getId());
                double readRate = 0, writeRate = 0;
                if (prev != null && prev.getTimestamp() > 0) {
                    long timeDiffMs = System.currentTimeMillis() - prev.getTimestamp();
                    if (timeDiffMs > 0) {
                        readRate = (double) (totalReadOps - prev.getReadOps()) / (timeDiffMs / 1000.0);
                        writeRate = (double) (totalWriteOps - prev.getWriteOps()) / (timeDiffMs / 1000.0);
                    }
                }
                prevCounters.put("hdfs_ops_" + namenodeInstance.getId(),
                        new PreviousCounter(totalReadOps, totalWriteOps));

                metrics.add(buildMetric(namenodeInstance.getId(), null, "hdfs_read_rate", readRate, "ops/s", now));
                metrics.add(buildMetric(namenodeInstance.getId(), null, "hdfs_write_rate", writeRate, "ops/s", now));
                metrics.add(buildMetric(null, host.getId(), "hdfs_capacity_used_pct",
                        capacityTotal > 0 ? (capacityUsed * 100.0 / capacityTotal) : 0, "%", now));
                metrics.add(buildMetric(null, host.getId(), "hdfs_live_datanodes", numLiveDataNodes, "count", now));
                metrics.add(buildMetric(null, host.getId(), "hdfs_dead_datanodes", numDeadDataNodes, "count", now));
            }
        } catch (Exception e) {
            log.warn("Failed to collect HDFS JMX metrics from {}: {}", jmxUrl, e.getMessage());
        }

        return metrics;
    }

    public List<MonitorMetricsRealtime> collectHBaseMetrics(ClusterComponentInstance rsInstance) {
        List<MonitorMetricsRealtime> metrics = new ArrayList<>();
        ClusterHost host = hostMapper.selectById(rsInstance.getHostId());
        if (host == null) return metrics;

        int jmxPort = (rsInstance.getJmxPort() != null) ? rsInstance.getJmxPort() : 16030;
        String jmxUrl = String.format("http://%s:%d/jmx?qry=Hadoop:service=HBase,name=RegionServer,sub=Server",
                host.getIpAddress(), jmxPort);

        try {
            String json = httpGet(jmxUrl);
            JSONObject root = JSON.parseObject(json);
            JSONArray beans = root.getJSONArray("beans");

            if (beans != null && !beans.isEmpty()) {
                JSONObject bean = beans.getJSONObject(0);
                LocalDateTime now = LocalDateTime.now();

                long readReqCount = bean.getLongValue("readRequestsCount");
                long writeReqCount = bean.getLongValue("writeRequestsCount");

                PreviousCounter prev = prevCounters.get("hbase_req_" + rsInstance.getId());
                double readRate = 0, writeRate = 0;
                if (prev != null && prev.getTimestamp() > 0) {
                    long timeDiffMs = System.currentTimeMillis() - prev.getTimestamp();
                    if (timeDiffMs > 0) {
                        readRate = (double) (readReqCount - prev.getReadOps()) / (timeDiffMs / 1000.0);
                        writeRate = (double) (writeReqCount - prev.getWriteOps()) / (timeDiffMs / 1000.0);
                    }
                }
                prevCounters.put("hbase_req_" + rsInstance.getId(),
                        new PreviousCounter(readReqCount, writeReqCount));

                metrics.add(buildMetric(rsInstance.getId(), null, "hbase_read_req_rate", readRate, "req/s", now));
                metrics.add(buildMetric(rsInstance.getId(), null, "hbase_write_req_rate", writeRate, "req/s", now));
            }
        } catch (Exception e) {
            log.warn("Failed to collect HBase JMX metrics: {}", e.getMessage());
        }

        return metrics;
    }

    public List<MonitorMetricsRealtime> collectFlinkMetrics(ClusterComponentInstance jmInstance) {
        List<MonitorMetricsRealtime> metrics = new ArrayList<>();
        ClusterHost host = hostMapper.selectById(jmInstance.getHostId());
        if (host == null) return metrics;

        int restPort = (jmInstance.getServicePort() != null) ? jmInstance.getServicePort() : 8081;
        String baseUrl = String.format("http://%s:%d", host.getIpAddress(), restPort);
        LocalDateTime now = LocalDateTime.now();

        try {
            String overviewJson = httpGet(baseUrl + "/overview");
            JSONObject overview = JSON.parseObject(overviewJson);

            int taskManagers = overview.getIntValue("taskmanagers");
            int slotsTotal = overview.getIntValue("slots-total");
            int slotsAvailable = overview.getIntValue("slots-available");

            metrics.add(buildMetric(jmInstance.getId(), null, "flink_taskmanagers", taskManagers, "count", now));
            metrics.add(buildMetric(jmInstance.getId(), null, "flink_running_jobs", overview.getIntValue("jobs-running"), "count", now));
            metrics.add(buildMetric(jmInstance.getId(), null, "flink_slots_available", slotsAvailable, "count", now));
            metrics.add(buildMetric(jmInstance.getId(), null, "flink_slots_usage_pct",
                    slotsTotal > 0 ? (1 - (double) slotsAvailable / slotsTotal) * 100 : 0, "%", now));

            String jmMetricsJson = httpGet(baseUrl + "/jobmanager/metrics");
            JSONArray jmMetrics = JSON.parseArray(jmMetricsJson);
            for (int i = 0; i < jmMetrics.size(); i++) {
                JSONObject m = jmMetrics.getJSONObject(i);
                String id = m.getString("id");
                double val = m.getDoubleValue("value");
                if (id.contains("heap") || id.contains("metaspace")) {
                    metrics.add(buildMetric(jmInstance.getId(), null,
                            "flink_jm_" + id.replace(".", "_"), val, "bytes", now));
                }
            }
        } catch (Exception e) {
            log.warn("Failed to collect Flink metrics from {}: {}", baseUrl, e.getMessage());
        }

        return metrics;
    }

    public List<MonitorMetricsRealtime> collectSparkMetrics(ClusterComponentInstance masterInstance) {
        List<MonitorMetricsRealtime> metrics = new ArrayList<>();
        ClusterHost host = hostMapper.selectById(masterInstance.getHostId());
        if (host == null) return metrics;

        int restPort = (masterInstance.getServicePort() != null) ? masterInstance.getServicePort() : 8080;
        String url = String.format("http://%s:%d/json/", host.getIpAddress(), restPort);
        LocalDateTime now = LocalDateTime.now();

        try {
            String json = httpGet(url);
            JSONObject root = JSON.parseObject(json);

            String status = root.getString("status");
            int aliveWorkers = root.getIntValue("aliveworkers");
            int coresTotal = root.getIntValue("cores");
            int coresUsed = root.getIntValue("coresused");
            long memTotal = root.getLongValue("memory");
            long memUsed = root.getLongValue("memoryused");

            metrics.add(buildMetric(masterInstance.getId(), null, "spark_alive_workers", aliveWorkers, "count", now));
            metrics.add(buildMetric(masterInstance.getId(), null, "spark_master_status",
                    "ALIVE".equalsIgnoreCase(status) ? 1 : 0, "", now));
            metrics.add(buildMetric(masterInstance.getId(), null, "spark_core_usage_pct",
                    coresTotal > 0 ? (double) coresUsed / coresTotal * 100 : 0, "%", now));
            metrics.add(buildMetric(masterInstance.getId(), null, "spark_mem_usage_pct",
                    memTotal > 0 ? (double) memUsed / memTotal * 100 : 0, "%", now));
        } catch (Exception e) {
            log.warn("Failed to collect Spark metrics from {}: {}", url, e.getMessage());
        }

        return metrics;
    }

    public List<MonitorMetricsRealtime> collectSystemMetrics(ClusterHost host) {
        List<MonitorMetricsRealtime> metrics = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        try {
            oshi.SystemInfo systemInfo = new oshi.SystemInfo();
            oshi.hardware.CentralProcessor processor = systemInfo.getHardware().getProcessor();
            oshi.software.os.OperatingSystem hostOs = systemInfo.getOperatingSystem();
            double cpuLoad = processor.getSystemCpuLoad(500) * 100.0;
            if (cpuLoad < 0.01 || Double.isNaN(cpuLoad)) {
                cpuLoad = 1.0 /* load avg not available */ * 100.0;
            }
            if (cpuLoad < 0.01 || Double.isNaN(cpuLoad)) cpuLoad = 1.0;
            int cpuCores = processor.getLogicalProcessorCount();

            metrics.add(buildMetric(null, host.getId(), "cpu_usage", Math.round(cpuLoad * 100.0) / 100.0, "%", now));
            metrics.add(buildMetric(null, host.getId(), "cpu_cores", cpuCores, "count", now));

            oshi.hardware.GlobalMemory memory = systemInfo.getHardware().getMemory();
            long totalMem = memory.getTotal();
            long availMem = memory.getAvailable();
            double memUsagePct = totalMem > 0 ? (1.0 - (double) availMem / totalMem) * 100 : 0;

            metrics.add(buildMetric(null, host.getId(), "mem_usage", Math.round(memUsagePct * 100.0) / 100.0, "%", now));
            metrics.add(buildMetric(null, host.getId(), "mem_total_gb", (double) totalMem / (1024 * 1024 * 1024), "GB", now));
            metrics.add(buildMetric(null, host.getId(), "mem_available_gb", (double) availMem / (1024 * 1024 * 1024), "GB", now));

            List<oshi.hardware.HWDiskStore> diskStores = systemInfo.getHardware().getDiskStores();
            double totalDiskReadBytes = 0, totalDiskWriteBytes = 0;
            for (oshi.hardware.HWDiskStore disk : diskStores) {
                totalDiskReadBytes += disk.getReadBytes();
                totalDiskWriteBytes += disk.getWriteBytes();
            }

            PreviousCounter prevDisk = prevCounters.get("disk_io_" + host.getId());
            double diskReadRate = 0, diskWriteRate = 0;
            if (prevDisk != null && prevDisk.getTimestamp() > 0) {
                long timeDiffMs = System.currentTimeMillis() - prevDisk.getTimestamp();
                if (timeDiffMs > 0) {
                    diskReadRate = (totalDiskReadBytes - prevDisk.getReadOps()) / (timeDiffMs / 1000.0);
                    diskWriteRate = (totalDiskWriteBytes - prevDisk.getWriteOps()) / (timeDiffMs / 1000.0);
                }
            }
            prevCounters.put("disk_io_" + host.getId(),
                    new PreviousCounter((long) totalDiskReadBytes, (long) totalDiskWriteBytes));

            metrics.add(buildMetric(null, host.getId(), "disk_read_rate_mb", diskReadRate / (1024 * 1024), "MB/s", now));
            metrics.add(buildMetric(null, host.getId(), "disk_write_rate_mb", diskWriteRate / (1024 * 1024), "MB/s", now));

        } catch (Exception e) {
            log.warn("Failed to collect system metrics for host {}: {}", host.getHostName(), e.getMessage());
        }

        return metrics;
    }

    public List<MonitorMetricsRealtime> collectDiskUsageViaSsh(ClusterHost host, SshExecutorService sshExecutor) {
        List<MonitorMetricsRealtime> metrics = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        String command = "df -h --output=target,pcent,size,used,avail 2>/dev/null || df -h | tail -n +2";
        SshExecutorService.CommandResult result = sshExecutor.execute(
                host.getIpAddress(),
                host.getSshPort(),
                host.getSshUser(),
                host.getSshPassword(),
                command
        );

        if (!result.isSuccess()) {
            log.warn("df command failed on {}: {}", host.getIpAddress(), result.getError());
            return metrics;
        }

        String[] lines = result.getStdout().split("\n");
        double maxUsage = 0;
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;

            String[] parts = line.split("\\s+");
            if (parts.length >= 2) {
                String mountPoint = parts[0];
                String usageStr = parts[1].replace("%", "");
                try {
                    double usagePct = Double.parseDouble(usageStr);
                    String metricKey = "disk_usage_pct_" + mountPoint.replace("/", "_");
                    metrics.add(buildMetric(null, host.getId(), metricKey, usagePct, "%", now));
                    if (usagePct > maxUsage) maxUsage = usagePct;
                } catch (NumberFormatException ignored) {}
            }
        }

        metrics.add(buildMetric(null, host.getId(), "disk_usage_pct", maxUsage, "%", now));
        return metrics;
    }

    @Scheduled(fixedDelayString = "${hadoop.cluster.monitor.collect-interval:5000}")
    public void scheduledCollectAll() {
        long startTime = System.currentTimeMillis();
        List<MonitorMetricsRealtime> allMetrics = new ArrayList<>();

        try {
            List<ClusterHost> hosts = hostMapper.selectList(null);
            for (ClusterHost host : hosts) {
                try {
                    List<MonitorMetricsRealtime> systemMetrics = collectSystemMetrics(host);
                    allMetrics.addAll(systemMetrics);
                } catch (Exception e) {
                    log.warn("System metrics collection failed for host {}: {}", host.getHostName(), e.getMessage());
                }
            }

            List<ClusterComponentInstance> namenodes = instanceMapper.selectList(
                    new LambdaQueryWrapper<ClusterComponentInstance>()
                            .eq(ClusterComponentInstance::getComponentType, "NAMENODE")
                            .eq(ClusterComponentInstance::getIsMonitored, 1));
            for (ClusterComponentInstance nn : namenodes) {
                try {
                    allMetrics.addAll(collectHdfsMetrics(nn));
                } catch (Exception e) {
                    log.warn("HDFS metrics collection failed for {}: {}", nn.getInstanceName(), e.getMessage());
                }
            }

            List<ClusterComponentInstance> regionServers = instanceMapper.selectList(
                    new LambdaQueryWrapper<ClusterComponentInstance>()
                            .eq(ClusterComponentInstance::getComponentType, "HBASE_REGIONSERVER")
                            .eq(ClusterComponentInstance::getIsMonitored, 1));
            for (ClusterComponentInstance rs : regionServers) {
                try {
                    allMetrics.addAll(collectHBaseMetrics(rs));
                } catch (Exception e) {
                    log.warn("HBase metrics collection failed for {}: {}", rs.getInstanceName(), e.getMessage());
                }
            }

            List<ClusterComponentInstance> flinkJms = instanceMapper.selectList(
                    new LambdaQueryWrapper<ClusterComponentInstance>()
                            .eq(ClusterComponentInstance::getComponentType, "FLINK_JOBMANAGER")
                            .eq(ClusterComponentInstance::getIsMonitored, 1));
            for (ClusterComponentInstance fm : flinkJms) {
                try {
                    allMetrics.addAll(collectFlinkMetrics(fm));
                } catch (Exception e) {
                    log.warn("Flink metrics collection failed for {}: {}", fm.getInstanceName(), e.getMessage());
                }
            }

            List<ClusterComponentInstance> sparkMasters = instanceMapper.selectList(
                    new LambdaQueryWrapper<ClusterComponentInstance>()
                            .eq(ClusterComponentInstance::getComponentType, "SPARK_MASTER")
                            .eq(ClusterComponentInstance::getIsMonitored, 1));
            for (ClusterComponentInstance sm : sparkMasters) {
                try {
                    allMetrics.addAll(collectSparkMetrics(sm));
                } catch (Exception e) {
                    log.warn("Spark metrics collection failed for {}: {}", sm.getInstanceName(), e.getMessage());
                }
            }

            if (!allMetrics.isEmpty()) {
                metricsMapper.deleteOldRecords(LocalDateTime.now().minusHours(1));
                metricsMapper.insertBatch(allMetrics);
            }

            long elapsed = System.currentTimeMillis() - startTime;
            log.debug("Metrics collection completed: {} metrics in {}ms", allMetrics.size(), elapsed);

        } catch (Exception e) {
            log.error("Scheduled metrics collection failed", e);
        }
    }

    private String httpGet(String url) throws Exception {
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new RuntimeException("HTTP " + response.code() + ": " + response.message());
            }
            return response.body().string();
        }
    }

    private MonitorMetricsRealtime buildMetric(Long instanceId, Long hostId,
                                                String key, double value, String unit,
                                                LocalDateTime time) {
        MonitorMetricsRealtime m = new MonitorMetricsRealtime();
        m.setInstanceId(instanceId);
        m.setHostId(hostId);
        m.setMetricKey(key);
        m.setMetricValue(value);
        m.setMetricUnit(unit);
        m.setCollectedAt(time);
        return m;
    }

    @Data
    @AllArgsConstructor
    private static class PreviousCounter {
        private long readOps;
        private long writeOps;
        private long timestamp = System.currentTimeMillis();

        public PreviousCounter(long readOps, long writeOps) {
            this.readOps = readOps;
            this.writeOps = writeOps;
            this.timestamp = System.currentTimeMillis();
        }
    }
}
