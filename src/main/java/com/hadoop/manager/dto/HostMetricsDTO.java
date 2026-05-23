package com.hadoop.manager.dto;

import lombok.Data;

@Data
public class HostMetricsDTO {
    private Long id;
    private String hostName;
    private String ipAddress;
    private String status;
    private double cpuUsage;
    private double memUsage;
    private double diskUsage;
    private int cpuCores;
    private double memTotalGb;
    private double diskReadRate;
    private double diskWriteRate;
}
