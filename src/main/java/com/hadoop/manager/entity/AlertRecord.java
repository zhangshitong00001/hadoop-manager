package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("alert_record")
public class AlertRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ruleId;
    private String ruleName;
    private String level;
    private String metricKey;
    private Double triggerValue;
    private Double threshold;
    private Long targetHostId;
    private String targetHostIp;
    private Long targetInstanceId;
    private String description;
    private String status;
    private LocalDateTime firedAt;
    private LocalDateTime acknowledgedAt;
    private Long acknowledgedBy;
    private LocalDateTime resolvedAt;
    private Double resolvedValue;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
