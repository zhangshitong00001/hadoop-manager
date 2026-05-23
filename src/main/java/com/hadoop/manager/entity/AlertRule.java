package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("alert_rule")
public class AlertRule {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String ruleName;
    private String metricKey;
    private String comparator;
    private Double threshold;
    private Integer durationSeconds;
    private String level;
    private String notifyChannels;
    private String notifyEmails;
    private String notifyWebhookUrl;
    private Long targetHostId;
    private Long targetInstanceId;
    private Integer enabled;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
