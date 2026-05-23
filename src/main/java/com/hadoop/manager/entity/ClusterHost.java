package com.hadoop.manager.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName("cluster_host")
public class ClusterHost {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String hostName;
    private String ipAddress;
    private Integer sshPort;
    private String sshUser;
    private String sshAuthType;
    private String sshPassword;
    private String osType;
    private Integer cpuCores;
    private Double memoryGb;
    private Double diskGb;
    private String status;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(exist = false)
    private List<ClusterComponentInstance> components;
}
