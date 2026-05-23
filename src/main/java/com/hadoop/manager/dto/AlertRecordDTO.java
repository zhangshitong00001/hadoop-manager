package com.hadoop.manager.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AlertRecordDTO {
    private Long id;
    private String ruleName;
    private String level;
    private String metricKey;
    private double triggerValue;
    private double threshold;
    private String status;
    private String targetHostIp;
    private String description;
    private LocalDateTime firedAt;
    private LocalDateTime acknowledgedAt;
    private LocalDateTime resolvedAt;
}
