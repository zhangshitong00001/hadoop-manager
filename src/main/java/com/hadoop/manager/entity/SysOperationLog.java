package com.hadoop.manager.entity;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;
@Data
@TableName("sys_operation_log")
public class SysOperationLog {
    @TableId(type = IdType.AUTO) private Long id;
    private Long userId;
    private String username;
    private String operation;
    private String targetType;
    private Long targetId;
    private String detail;
    private String ipAddress;
    private String status;
    @TableField(fill = FieldFill.INSERT) private LocalDateTime createdAt;
}
