package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("monitor_metrics_realtime")
public class MonitorMetricsRealtime {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long hostId;
    private Long instanceId;
    private String metricKey;
    private Double metricValue;
    private String metricUnit;
    private LocalDateTime collectedAt;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
