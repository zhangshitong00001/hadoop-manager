package com.hadoop.manager.dto;

import lombok.Data;

@Data
public class ClusterOverviewDTO {
    private int totalComponents;
    private int runningComponents;
    private int stoppedComponents;
    private int hostCount;
    private int alertRuleCount;
    private int firingAlertCount;
    private String healthStatus;
}
