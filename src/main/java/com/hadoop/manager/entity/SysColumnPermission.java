package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_column_permission")
public class SysColumnPermission {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tablePermId;
    private String columnName;
    private String permType;
    private String maskType;
    private Integer isActive;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(exist = false)
    private Long userId;
}
