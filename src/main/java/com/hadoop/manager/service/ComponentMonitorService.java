package com.hadoop.manager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hadoop.manager.entity.ClusterComponentInstance;
import com.hadoop.manager.entity.ClusterHost;
import com.hadoop.manager.mapper.ClusterComponentInstanceMapper;
import com.hadoop.manager.mapper.ClusterHostMapper;
import com.hadoop.manager.util.ComponentCommandConfig;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ComponentMonitorService {

    private final ClusterHostMapper hostMapper;
    private final ClusterComponentInstanceMapper instanceMapper;
    private final SshExecutorService sshExecutor;

    public ComponentStatusResult checkInstanceStatus(ClusterComponentInstance instance) {
        ClusterHost host = hostMapper.selectById(instance.getHostId());
        if (host == null) {
            log.warn("Host not found for instance: {}", instance.getInstanceName());
            return new ComponentStatusResult(false, "UNKNOWN", "Host not found", -1);
        }

        ComponentCommandConfig cmdConfig = ComponentCommandConfig.forType(instance.getComponentType());
        if (cmdConfig == null) {
            log.warn("Unknown component type: {}", instance.getComponentType());
            return new ComponentStatusResult(false, "UNKNOWN", "Unknown component type", -1);
        }

        String homePath = (instance.getHomePath() != null) ? instance.getHomePath()
                : cmdConfig.getDefaultHome();

        String statusCommand = cmdConfig.getStatusCommand()
                .replace("{HOME}", homePath);

        log.debug("Checking component status: type={}, instance={}, host={}, cmd=[{}]",
                instance.getComponentType(), instance.getInstanceName(),
                host.getIpAddress(), statusCommand);

        SshExecutorService.ComponentStatusResult result = sshExecutor.getComponentStatus(
                host.getIpAddress(),
                host.getSshPort(),
                host.getSshUser(),
                host.getSshPassword(),
                instance.getComponentType(),
                statusCommand
        );

        String newStatus = result.isRunning() ? "RUNNING" : "STOPPED";
        instance.setStatus(newStatus);
        instance.setLastStatusAt(LocalDateTime.now());
        instanceMapper.updateById(instance);

        return new ComponentStatusResult(
                result.isRunning(),
                newStatus,
                result.getRawOutput(),
                result.getPid()
        );
    }

    public List<StatusChange> checkAllInstances() {
        List<ClusterComponentInstance> instances = instanceMapper.selectList(
                new LambdaQueryWrapper<ClusterComponentInstance>()
                        .eq(ClusterComponentInstance::getIsMonitored, 1));

        List<StatusChange> changes = new ArrayList<>();

        for (ClusterComponentInstance instance : instances) {
            String previousStatus = instance.getStatus();
            ComponentStatusResult result = checkInstanceStatus(instance);

            if (!previousStatus.equals(result.getStatus())) {
                changes.add(new StatusChange(
                        instance.getId(),
                        instance.getInstanceName(),
                        instance.getComponentType(),
                        previousStatus,
                        result.getStatus(),
                        LocalDateTime.now()
                ));
                log.info("Component status changed: {} ({}): {} -> {}",
                        instance.getInstanceName(), instance.getComponentType(),
                        previousStatus, result.getStatus());
            }
        }

        return changes;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean startComponent(Long instanceId) {
        return controlComponent(instanceId, "START");
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean stopComponent(Long instanceId) {
        return controlComponent(instanceId, "STOP");
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean restartComponent(Long instanceId) {
        return controlComponent(instanceId, "RESTART");
    }

    private boolean controlComponent(Long instanceId, String action) {
        ClusterComponentInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null) {
            log.warn("Instance not found: id={}", instanceId);
            return false;
        }

        ClusterHost host = hostMapper.selectById(instance.getHostId());
        if (host == null) {
            log.warn("Host not found: id={}", instance.getHostId());
            return false;
        }

        ComponentCommandConfig cmdConfig = ComponentCommandConfig.forType(instance.getComponentType());
        if (cmdConfig == null) {
            log.warn("Unknown component type: {}", instance.getComponentType());
            return false;
        }

        String homePath = (instance.getHomePath() != null) ? instance.getHomePath()
                : cmdConfig.getDefaultHome();

        String startCommand = cmdConfig.getStartCommand().replace("{HOME}", homePath);
        String stopCommand = cmdConfig.getStopCommand().replace("{HOME}", homePath);

        boolean success = sshExecutor.controlComponent(
                host.getIpAddress(),
                host.getSshPort(),
                host.getSshUser(),
                host.getSshPassword(),
                startCommand,
                stopCommand,
                action
        );

        if (success) {
            try {
                Thread.sleep(3000);
            } catch (InterruptedException ignored) {}
            checkInstanceStatus(instance);
        }

        return success;
    }

    public List<ClusterComponentInstance> getAllInstanceStatus() {
        return instanceMapper.selectList(
                new LambdaQueryWrapper<ClusterComponentInstance>()
                        .orderByAsc(ClusterComponentInstance::getComponentType,
                                ClusterComponentInstance::getInstanceName));
    }

    public Map<String, List<ClusterComponentInstance>> getInstancesGroupByHost() {
        List<ClusterComponentInstance> instances = getAllInstanceStatus();
        Map<String, List<ClusterComponentInstance>> grouped = new LinkedHashMap<>();

        for (ClusterComponentInstance inst : instances) {
            ClusterHost host = hostMapper.selectById(inst.getHostId());
            String hostName = (host != null) ? host.getHostName() : "unknown";
            grouped.computeIfAbsent(hostName, k -> new ArrayList<>()).add(inst);
        }

        return grouped;
    }

    @Data
    @AllArgsConstructor
    public static class ComponentStatusResult {
        private boolean running;
        private String status;
        private String rawOutput;
        private int pid;
    }

    @Data
    @AllArgsConstructor
    public static class StatusChange {
        private Long instanceId;
        private String instanceName;
        private String componentType;
        private String oldStatus;
        private String newStatus;
        private LocalDateTime changeTime;
    }
}
