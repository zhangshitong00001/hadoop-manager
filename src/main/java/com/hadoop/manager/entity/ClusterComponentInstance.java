package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cluster_component_instance")
public class ClusterComponentInstance {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String componentType;
    private String instanceName;
    private Long hostId;
    private Integer servicePort;
    private Integer jmxPort;
    private Integer jmxHttps;
    private String homePath;
    private String status;
    private LocalDateTime lastStatusAt;
    private Integer isMonitored;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableField(exist = false)
    private String hostName;
    @TableField(exist = false)
    private String ipAddress;
    @TableField(exist = false)
    private ClusterHost host;
}
