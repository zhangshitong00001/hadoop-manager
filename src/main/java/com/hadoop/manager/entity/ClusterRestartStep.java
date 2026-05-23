package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@TableName("cluster_restart_step")
public class ClusterRestartStep {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private String stepKey;
    private String stepName;
    private Integer stepOrder;
    private Long instanceId;
    private String status;
    private String errorDetail;
    private LocalDateTime finishedAt;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    public ClusterRestartStep(Long taskId, String stepKey, String stepName,
                              Integer stepOrder, Long instanceId,
                              String status, String errorDetail) {
        this.taskId = taskId;
        this.stepKey = stepKey;
        this.stepName = stepName;
        this.stepOrder = stepOrder;
        this.instanceId = instanceId;
        this.status = status;
        this.errorDetail = errorDetail;
    }
}
