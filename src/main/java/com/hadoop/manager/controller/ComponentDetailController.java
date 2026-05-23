package com.hadoop.manager.controller;

import com.hadoop.manager.entity.ClusterComponentInstance;
import com.hadoop.manager.entity.ClusterHost;
import com.hadoop.manager.mapper.ClusterComponentInstanceMapper;
import com.hadoop.manager.mapper.ClusterHostMapper;
import com.hadoop.manager.util.ApiResponse;
import com.hadoop.manager.util.ComponentCommandConfig;
import lombok.Data;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/components")
@RequiredArgsConstructor
public class ComponentDetailController {

    private final ClusterComponentInstanceMapper instanceMapper;
    private final ClusterHostMapper hostMapper;

    /**
     * 获取单个组件详情
     */
    @GetMapping("/{id}")
    public ApiResponse<ClusterComponentInstance> getDetail(@PathVariable Long id) {
        ClusterComponentInstance inst = instanceMapper.selectById(id);
        if (inst == null) return ApiResponse.error(404, "组件不存在");
        ClusterHost host = hostMapper.selectById(inst.getHostId());
        if (host != null) inst.setHost(host);
        return ApiResponse.success(inst);
    }

    /**
     * 获取组件运行日志（通过 SSH tail）
     * GET /api/components/{id}/logs?lines=100
     */
    @GetMapping("/{id}/logs")
    public ApiResponse<LogResponse> getLogs(@PathVariable Long id,
            @RequestParam(defaultValue = "100") int lines) {
        ClusterComponentInstance inst = instanceMapper.selectById(id);
        if (inst == null) return ApiResponse.error(404, "组件不存在");
        ClusterHost host = hostMapper.selectById(inst.getHostId());
        if (host == null) return ApiResponse.error(404, "主机不存在");

        String logPath = resolveLogPath(inst);
        if (logPath == null) {
            return ApiResponse.error(400, "未知的组件类型，无法确定日志路径");
        }

        List<String> logLines = fetchLogsViaHttp(host, inst.getComponentType(), lines);

        LogResponse resp = new LogResponse();
        resp.setInstanceName(inst.getInstanceName());
        resp.setComponentType(inst.getComponentType());
        resp.setLogPath(logPath);
        resp.setHostName(host.getHostName());
        resp.setLines(logLines);
        return ApiResponse.success(resp);
    }

    /**
     * 获取组件 JMX 指标
     * GET /api/components/{id}/jmx
     */
    @GetMapping("/{id}/jmx")
    public ApiResponse<List<JmxMetric>> getJmxMetrics(@PathVariable Long id) {
        ClusterComponentInstance inst = instanceMapper.selectById(id);
        if (inst == null) return ApiResponse.error(404, "组件不存在");
        ClusterHost host = hostMapper.selectById(inst.getHostId());
        if (host == null) return ApiResponse.error(404, "主机不存在");

        int jmxPort = inst.getJmxPort() != null && inst.getJmxPort() > 0
                ? inst.getJmxPort() : ComponentCommandConfig.ComponentGroup.getJmxPort(inst.getComponentType(), 0);
        if (jmxPort <= 0) {
            return ApiResponse.error(400, "该组件没有 JMX 端口配置");
        }

        List<JmxMetric> metrics = fetchJmxMetrics(host.getIpAddress(), jmxPort);
        return ApiResponse.success(metrics);
    }

    // ============================================================
    // 日志路径解析
    // ============================================================

    private String resolveLogPath(ClusterComponentInstance inst) {
        String home = inst.getHomePath() != null ? inst.getHomePath() : "";
        String type = inst.getComponentType().toUpperCase();
        String user = "hadoop"; // 常见启动用户
        String host = "localhost";

        switch (type) {
            case "NAMENODE":      return home + "/logs/hadoop-" + user + "-namenode-" + host + ".log";
            case "DATANODE":      return home + "/logs/hadoop-" + user + "-datanode-" + host + ".log";
            case "JOURNALNODE":   return home + "/logs/hadoop-" + user + "-journalnode-" + host + ".log";
            case "RESOURCEMANAGER": return home + "/logs/yarn-" + user + "-resourcemanager-" + host + ".log";
            case "NODEMANAGER":   return home + "/logs/yarn-" + user + "-nodemanger-" + host + ".log";
            case "MAPREDUCE_HISTORYSERVER": return home + "/logs/mapred-" + user + "-historyserver-" + host + ".log";
            case "HBASE_MASTER":  return home + "/logs/hbase-" + user + "-master-" + host + ".log";
            case "HBASE_REGIONSERVER": return home + "/logs/hbase-" + user + "-regionserver-" + host + ".log";
            case "HIVESERVER2":   return home + "/logs/hive-server2.log";
            case "HIVE_METASTORE": return home + "/logs/hive-metastore.log";
            case "ZOOKEEPER":     return home + "/logs/zookeeper-" + user + "-server-" + host + ".log";
            case "SPARK_MASTER":  return home + "/logs/spark-" + user + "-org.apache.spark.deploy.master.Master-1-" + host + ".out";
            case "SPARK_WORKER":  return home + "/logs/spark-" + user + "-org.apache.spark.deploy.worker.Worker-1-" + host + ".out";
            case "SPARK_HISTORYSERVER": return home + "/logs/spark-" + user + "-org.apache.spark.deploy.history.HistoryServer-1-" + host + ".out";
            case "FLINK_JOBMANAGER":  return home + "/log/flink-" + user + "-standalonesession-0-" + host + ".log";
            case "FLINK_TASKMANAGER": return home + "/log/flink-" + user + "-taskexecutor-0-" + host + ".log";
            case "KAFKA_BROKER":  return home + "/logs/server.log";
            default:              return home + "/logs/" + type.toLowerCase() + ".log";
        }
    }

    // ============================================================
    // HTTP 日志服务调用（直连节点，不走 SSH）
    // ============================================================

    private List<String> fetchLogsViaHttp(ClusterHost host, String componentType, int lines) {
        List<String> result = new ArrayList<>();
        String url = String.format("http://%s:19999/logs?component=%s&lines=%d",
                host.getIpAddress(), componentType, lines);
        try {
            java.net.URL logUrl = new java.net.URL(url);
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) logUrl.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(5000);
            if (conn.getResponseCode() == 200) {
                try (java.util.Scanner scanner = new java.util.Scanner(conn.getInputStream(), "UTF-8")) {
                    String json = scanner.useDelimiter("\\A").next();
                    com.alibaba.fastjson2.JSONObject obj = com.alibaba.fastjson2.JSON.parseObject(json);
                    if (obj.containsKey("lines")) {
                        com.alibaba.fastjson2.JSONArray linesArr = obj.getJSONArray("lines");
                        for (int i = 0; i < linesArr.size(); i++) {
                            result.add(linesArr.getString(i));
                        }
                    } else if (obj.containsKey("error")) {
                        result.add("[日志服务器] " + obj.getString("error"));
                    }
                }
            } else {
                result.add("[日志服务器] HTTP " + conn.getResponseCode());
            }
        } catch (Exception e) {
            result.add("[日志服务器] 连接失败: " + e.getMessage());
        }
        return result;
    }

    // ============================================================
    // JMX 采集
    // ============================================================

    private List<JmxMetric> fetchJmxMetrics(String ip, int port) {
        List<JmxMetric> metrics = new ArrayList<>();
        String url = String.format("http://%s:%d/jmx", ip, port);
        try {
            java.net.URL jmxUrl = new java.net.URL(url);
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) jmxUrl.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("Accept", "application/json");

            if (conn.getResponseCode() == 200) {
                try (Scanner scanner = new Scanner(conn.getInputStream(), "UTF-8")) {
                    String json = scanner.useDelimiter("\\A").next();
                    com.alibaba.fastjson2.JSONObject root = com.alibaba.fastjson2.JSON.parseObject(json);
                    com.alibaba.fastjson2.JSONArray beans = root.getJSONArray("beans");
                    if (beans != null) {
                        for (int i = 0; i < beans.size(); i++) {
                            com.alibaba.fastjson2.JSONObject bean = beans.getJSONObject(i);
                            String name = bean.getString("name");
                            for (String key : bean.keySet()) {
                                if (!key.equals("name")) {
                                    JmxMetric m = new JmxMetric();
                                    m.setBean(name != null ? name : "default");
                                    m.setName(key);
                                    Object val = bean.get(key);
                                    m.setValue(val != null ? val.toString() : "");
                                    metrics.add(m);
                                }
                            }
                        }
                    }
                }
            } else {
                metrics.add(new JmxMetric("error", "response", "HTTP " + conn.getResponseCode()));
            }
        } catch (Exception e) {
            metrics.add(new JmxMetric("error", "message", e.getMessage() != null ? e.getMessage() : "连接失败"));
        }
        return metrics;
    }

    // ============================================================
    // DTOs
    // ============================================================

    @Data
    public static class LogResponse {
        private String instanceName;
        private String componentType;
        private String logPath;
        private String hostName;
        private List<String> lines;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JmxMetric {
        private String bean;
        private String name;
        private String value;
    }
}
