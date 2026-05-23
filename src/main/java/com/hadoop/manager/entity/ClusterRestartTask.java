package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cluster_restart_task")
public class ClusterRestartTask {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String operator;
    private String mode;
    private String status;
    private String errorDetail;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
