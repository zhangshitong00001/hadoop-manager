package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_table_permission")
public class SysTablePermission {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String grantType;
    private Long grantId;
    private String dbName;
    private String tableName;
    private String permission;
    private Long createdBy;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
