package com.hadoop.manager.util;

import lombok.Getter;

import java.util.*;
import java.util.stream.Collectors;

@Getter
public enum ComponentCommandConfig {

    ZOOKEEPER(
            "ZOOKEEPER",
            ComponentGroup.COORDINATION,
            0,
            "/usr/local/zookeeper",
            "{HOME}/bin/zkServer.sh status",
            "{HOME}/bin/zkServer.sh start",
            "{HOME}/bin/zkServer.sh stop"
    ),

    NAMENODE(
            "NAMENODE",
            ComponentGroup.STORAGE,
            1,
            "/usr/local/hadoop",
            "{HOME}/bin/hdfs --daemon status namenode",
            "{HOME}/bin/hdfs --daemon start namenode",
            "{HOME}/bin/hdfs --daemon stop namenode"
    ),
    DATANODE(
            "DATANODE",
            ComponentGroup.STORAGE,
            2,
            "/usr/local/hadoop",
            "{HOME}/bin/hdfs --daemon status datanode",
            "{HOME}/bin/hdfs --daemon start datanode",
            "{HOME}/bin/hdfs --daemon stop datanode"
    ),
    JOURNALNODE(
            "JOURNALNODE",
            ComponentGroup.STORAGE,
            1,
            "/usr/local/hadoop",
            "{HOME}/bin/hdfs --daemon status journalnode",
            "{HOME}/bin/hdfs --daemon start journalnode",
            "{HOME}/bin/hdfs --daemon stop journalnode"
    ),

    RESOURCEMANAGER(
            "RESOURCEMANAGER",
            ComponentGroup.SCHEDULER,
            3,
            "/usr/local/hadoop",
            "{HOME}/bin/yarn --daemon status resourcemanager",
            "{HOME}/bin/yarn --daemon start resourcemanager",
            "{HOME}/bin/yarn --daemon stop resourcemanager"
    ),
    NODEMANAGER(
            "NODEMANAGER",
            ComponentGroup.SCHEDULER,
            4,
            "/usr/local/hadoop",
            "{HOME}/bin/yarn --daemon status nodemanager",
            "{HOME}/bin/yarn --daemon start nodemanager",
            "{HOME}/bin/yarn --daemon stop nodemanager"
    ),

    MAPREDUCE_HISTORYSERVER(
            "MAPREDUCE_HISTORYSERVER",
            ComponentGroup.COMPUTATION,
            5,
            "/usr/local/hadoop",
            "{HOME}/bin/mapred --daemon status historyserver",
            "{HOME}/bin/mapred --daemon start historyserver",
            "{HOME}/bin/mapred --daemon stop historyserver"
    ),

    HBASE_MASTER(
            "HBASE_MASTER",
            ComponentGroup.STORAGE,
            6,
            "/usr/local/hbase",
            "{HOME}/bin/hbase-daemon.sh status master",
            "{HOME}/bin/hbase-daemon.sh start master",
            "{HOME}/bin/hbase-daemon.sh stop master"
    ),
    HBASE_REGIONSERVER(
            "HBASE_REGIONSERVER",
            ComponentGroup.STORAGE,
            7,
            "/usr/local/hbase",
            "{HOME}/bin/hbase-daemon.sh status regionserver",
            "{HOME}/bin/hbase-daemon.sh start regionserver",
            "{HOME}/bin/hbase-daemon.sh stop regionserver"
    ),

    HIVE_METASTORE(
            "HIVE_METASTORE",
            ComponentGroup.QUERY,
            8,
            "/usr/local/hive",
            "systemctl status hive-metastore",
            "systemctl start hive-metastore",
            "systemctl stop hive-metastore"
    ),
    HIVESERVER2(
            "HIVESERVER2",
            ComponentGroup.QUERY,
            9,
            "/usr/local/hive",
            "systemctl status hive-server2",
            "systemctl start hive-server2",
            "systemctl stop hive-server2"
    ),

    SPARK_MASTER(
            "SPARK_MASTER",
            ComponentGroup.COMPUTATION,
            10,
            "/usr/local/spark",
            "{HOME}/sbin/stop-master.sh; sleep 0; {HOME}/sbin/start-master.sh",
            "{HOME}/sbin/start-master.sh",
            "{HOME}/sbin/stop-master.sh"
    ),
    SPARK_WORKER(
            "SPARK_WORKER",
            ComponentGroup.COMPUTATION,
            11,
            "/usr/local/spark",
            "{HOME}/sbin/spark-daemon.sh status org.apache.spark.deploy.worker.Worker 1",
            "{HOME}/sbin/spark-daemon.sh start org.apache.spark.deploy.worker.Worker 1",
            "{HOME}/sbin/spark-daemon.sh stop org.apache.spark.deploy.worker.Worker 1"
    ),
    SPARK_HISTORYSERVER(
            "SPARK_HISTORYSERVER",
            ComponentGroup.COMPUTATION,
            12,
            "/usr/local/spark",
            "systemctl status spark-history-server",
            "systemctl start spark-history-server",
            "systemctl stop spark-history-server"
    ),
    SPARK_THRIFTSERVER(
            "SPARK_THRIFTSERVER",
            ComponentGroup.QUERY,
            12,
            "/usr/local/spark",
            "systemctl status spark-thrift-server",
            "systemctl start spark-thrift-server",
            "systemctl stop spark-thrift-server"
    ),

    FLINK_JOBMANAGER(
            "FLINK_JOBMANAGER",
            ComponentGroup.COMPUTATION,
            13,
            "/usr/local/flink",
            "systemctl status flink-jobmanager",
            "systemctl start flink-jobmanager",
            "systemctl stop flink-jobmanager"
    ),
    FLINK_TASKMANAGER(
            "FLINK_TASKMANAGER",
            ComponentGroup.COMPUTATION,
            14,
            "/usr/local/flink",
            "systemctl status flink-taskmanager",
            "systemctl start flink-taskmanager",
            "systemctl stop flink-taskmanager"
    ),

    KAFKA_BROKER(
            "KAFKA_BROKER",
            ComponentGroup.COORDINATION,
            0,
            "/usr/local/kafka",
            "systemctl status kafka",
            "systemctl start kafka",
            "systemctl stop kafka"
    );

    private final String componentType;
    private final String group;
    private final int startOrder;
    private final String defaultHome;
    private final String statusCommand;
    private final String startCommand;
    private final String stopCommand;

    ComponentCommandConfig(String componentType, String group, int startOrder,
                           String defaultHome, String statusCommand,
                           String startCommand, String stopCommand) {
        this.componentType = componentType;
        this.group = group;
        this.startOrder = startOrder;
        this.defaultHome = defaultHome;
        this.statusCommand = statusCommand;
        this.startCommand = startCommand;
        this.stopCommand = stopCommand;
    }

    public static ComponentCommandConfig forType(String componentType) {
        for (ComponentCommandConfig config : values()) {
            if (config.getComponentType().equalsIgnoreCase(componentType)) {
                return config;
            }
        }
        return null;
    }

    public static List<ComponentCommandConfig> getStartOrder() {
        return Arrays.stream(values())
                .sorted((a, b) -> Integer.compare(a.startOrder, b.startOrder))
                .collect(Collectors.toList());
    }

    public static List<ComponentCommandConfig> getStopOrder() {
        return Arrays.stream(values())
                .sorted((a, b) -> Integer.compare(b.startOrder, a.startOrder))
                .collect(Collectors.toList());
    }

    public static List<ComponentCommandConfig> getByGroup(String group) {
        return Arrays.stream(values())
                .filter(c -> c.getGroup().equals(group))
                .sorted((a, b) -> Integer.compare(a.startOrder, b.startOrder))
                .collect(Collectors.toList());
    }

    public static class ComponentGroup {
        public static final String COORDINATION = "COORDINATION";
        public static final String STORAGE = "STORAGE";
        public static final String SCHEDULER = "SCHEDULER";
        public static final String COMPUTATION = "COMPUTATION";
        public static final String QUERY = "QUERY";

        public static final List<String> START_GROUP_ORDER = Arrays.asList(
                COORDINATION,
                STORAGE,
                SCHEDULER,
                COMPUTATION,
                QUERY
        );

        public static final List<String> STOP_GROUP_ORDER = Arrays.asList(
                QUERY,
                COMPUTATION,
                SCHEDULER,
                STORAGE,
                COORDINATION
        );

        public static int getJmxPort(String componentType, int defaultPort) {
            Map<String, Integer> ports = new HashMap<>();
            ports.put("NAMENODE", 9870);
            ports.put("DATANODE", 9864);
            ports.put("RESOURCEMANAGER", 8088);
            ports.put("NODEMANAGER", 8042);
            ports.put("HBASE_MASTER", 16010);
            ports.put("HBASE_REGIONSERVER", 16030);
            ports.put("HIVESERVER2", 10002);
            ports.put("FLINK_JOBMANAGER", 8081);
            ports.put("SPARK_MASTER", 8080);
            ports.put("SPARK_HISTORYSERVER", 18080);
            ports.put("MAPREDUCE_HISTORYSERVER", 19888);
            return ports.getOrDefault(componentType.toUpperCase(), defaultPort);
        }
    }
}
