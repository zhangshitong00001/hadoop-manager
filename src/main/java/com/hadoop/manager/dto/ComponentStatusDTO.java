package com.hadoop.manager.dto;

import lombok.Data;

@Data
public class ComponentStatusDTO {
    private Long id;
    private String componentType;
    private String instanceName;
    private String status;
    private String hostName;
    private String ipAddress;
    private Integer servicePort;
}
