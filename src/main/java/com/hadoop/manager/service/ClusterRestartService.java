package com.hadoop.manager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hadoop.manager.entity.ClusterComponentInstance;
import com.hadoop.manager.entity.ClusterHost;
import com.hadoop.manager.entity.ClusterRestartTask;
import com.hadoop.manager.entity.ClusterRestartStep;
import com.hadoop.manager.mapper.ClusterComponentInstanceMapper;
import com.hadoop.manager.mapper.ClusterHostMapper;
import com.hadoop.manager.mapper.ClusterRestartStepMapper;
import com.hadoop.manager.mapper.ClusterRestartTaskMapper;
import com.hadoop.manager.util.ComponentCommandConfig;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClusterRestartService {

    private final ComponentMonitorService componentMonitorService;
    private final ClusterHostMapper hostMapper;
    private final ClusterComponentInstanceMapper instanceMapper;
    private final ClusterRestartTaskMapper restartTaskMapper;
    private final ClusterRestartStepMapper restartStepMapper;

    private final ConcurrentMap<Long, RestartProgress> activeTasks = new ConcurrentHashMap<>();

    private final ExecutorService restartExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cluster-restart-worker");
        t.setDaemon(true);
        return t;
    });

    @PostConstruct
    public void init() {
        restartTaskMapper.updateRunningToFailed();
        log.info("ClusterRestartService initialized");
    }

    public Long submitRestartTask(String operatorName, RestartMode mode) {
        ClusterRestartTask task = new ClusterRestartTask();
        task.setOperator(operatorName);
        task.setMode(mode.name());
        task.setStatus("RUNNING");
        task.setStartedAt(LocalDateTime.now());
        restartTaskMapper.insert(task);

        Long taskId = task.getId();

        List<ClusterRestartStep> steps = generateSteps(taskId, mode);
        restartStepMapper.insertBatch(steps);

        RestartProgress progress = new RestartProgress(taskId, steps);
        activeTasks.put(taskId, progress);

        restartExecutor.submit(() -> {
            try {
                if (mode == RestartMode.FULL_RESTART || mode == RestartMode.STOP_ONLY) {
                    stopAllSequentially(taskId, progress);
                }
                if (mode == RestartMode.FULL_RESTART || mode == RestartMode.START_ONLY) {
                    startAllSequentially(taskId, progress);
                }
                progress.setCompleted(true);
                task.setStatus("COMPLETED");
                task.setFinishedAt(LocalDateTime.now());
                restartTaskMapper.updateById(task);
                log.info("集群重启任务 {} 完成", taskId);
            } catch (Exception e) {
                log.error("集群重启任务 {} 失败: {}", taskId, e.getMessage());
                task.setStatus("FAILED");
                task.setErrorDetail(e.getMessage());
                task.setFinishedAt(LocalDateTime.now());
                restartTaskMapper.updateById(task);
                progress.setCompleted(true);
                progress.setErrorMessage(e.getMessage());
            } finally {
                activeTasks.remove(taskId);
            }
        });

        log.info("集群重启任务已提交: taskId={}, mode={}, operator={}", taskId, mode, operatorName);
        return taskId;
    }

    private void stopAllSequentially(Long taskId, RestartProgress progress) {
        Map<String, List<ClusterComponentInstance>> componentsByType = getComponentsByType();

        for (String group : ComponentCommandConfig.ComponentGroup.STOP_GROUP_ORDER) {
            List<ComponentCommandConfig> groupConfigs =
                    ComponentCommandConfig.getByGroup(group);

            for (ComponentCommandConfig config : groupConfigs) {
                List<ClusterComponentInstance> instances =
                        componentsByType.getOrDefault(config.getComponentType(), Collections.emptyList())
                                .stream()
                                .filter(i -> i.getIsMonitored() == 1)
                                .collect(Collectors.toList());

                for (ClusterComponentInstance instance : instances) {
                    if (progress.isCancelled()) {
                        log.warn("重启任务 {} 已被取消", taskId);
                        return;
                    }

                    String stepKey = "STOP_" + instance.getInstanceName();
                    updateStep(taskId, stepKey, "RUNNING", null);

                    try {
                        ClusterHost host = hostMapper.selectById(instance.getHostId());
                        boolean ok = componentMonitorService.stopComponent(instance.getId());

                        if (ok) {
                            updateStep(taskId, stepKey, "SUCCESS", null);
                            progress.incrementCompleted();
                        } else {
                            String err = "停止失败: " + instance.getInstanceName();
                            updateStep(taskId, stepKey, "FAILED", err);
                            progress.incrementFailed();
                            if (progress.isStopOnError()) {
                                throw new RuntimeException(err);
                            }
                        }
                    } catch (Exception e) {
                        updateStep(taskId, stepKey, "FAILED", e.getMessage());
                        progress.incrementFailed();
                        if (progress.isStopOnError()) {
                            throw new RuntimeException("停止过程中止: " + e.getMessage());
                        }
                    }
                }
            }
        }
    }

    private void startAllSequentially(Long taskId, RestartProgress progress) {
        Map<String, List<ClusterComponentInstance>> componentsByType = getComponentsByType();

        for (String group : ComponentCommandConfig.ComponentGroup.START_GROUP_ORDER) {
            List<ComponentCommandConfig> groupConfigs =
                    ComponentCommandConfig.getByGroup(group);

            for (ComponentCommandConfig config : groupConfigs) {
                List<ClusterComponentInstance> instances =
                        componentsByType.getOrDefault(config.getComponentType(), Collections.emptyList())
                                .stream()
                                .filter(i -> i.getIsMonitored() == 1)
                                .collect(Collectors.toList());

                for (ClusterComponentInstance instance : instances) {
                    if (progress.isCancelled()) {
                        log.warn("启动任务 {} 已被取消", taskId);
                        return;
                    }

                    String stepKey = "START_" + instance.getInstanceName();
                    updateStep(taskId, stepKey, "RUNNING", null);

                    try {
                        boolean ok = componentMonitorService.startComponent(instance.getId());

                        if (ok) {
                            updateStep(taskId, stepKey, "SUCCESS", null);
                            progress.incrementCompleted();
                        } else {
                            String err = "启动失败: " + instance.getInstanceName();
                            updateStep(taskId, stepKey, "FAILED", err);
                            progress.incrementFailed();
                            if (progress.isStopOnError()) {
                                throw new RuntimeException(err);
                            }
                        }
                    } catch (Exception e) {
                        updateStep(taskId, stepKey, "FAILED", e.getMessage());
                        progress.incrementFailed();
                        if (progress.isStopOnError()) {
                            throw new RuntimeException("启动过程中止: " + e.getMessage());
                        }
                    }

                    try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                }
            }
        }
    }

    public void cancelTask(Long taskId) {
        RestartProgress progress = activeTasks.get(taskId);
        if (progress != null) {
            progress.setCancelled(true);
            log.info("集群重启任务 {} 已标记取消", taskId);
        }
    }

    public RestartProgress getProgress(Long taskId) {
        RestartProgress live = activeTasks.get(taskId);
        if (live != null) {
            return live;
        }
        return loadProgressFromDb(taskId);
    }

    private Map<String, List<ClusterComponentInstance>> getComponentsByType() {
        List<ClusterComponentInstance> allInstances = instanceMapper.selectList(
                new LambdaQueryWrapper<ClusterComponentInstance>()
                        .eq(ClusterComponentInstance::getIsMonitored, 1));

        return allInstances.stream()
                .collect(Collectors.groupingBy(ClusterComponentInstance::getComponentType));
    }

    private List<ClusterRestartStep> generateSteps(Long taskId, RestartMode mode) {
        List<ClusterRestartStep> steps = new ArrayList<>();
        List<ClusterComponentInstance> instances = instanceMapper.selectList(
                new LambdaQueryWrapper<ClusterComponentInstance>()
                        .eq(ClusterComponentInstance::getIsMonitored, 1));

        int order = 0;
        if (mode == RestartMode.FULL_RESTART || mode == RestartMode.STOP_ONLY) {
            List<String> stopOrder = ComponentCommandConfig.ComponentGroup.STOP_GROUP_ORDER;
            for (String group : stopOrder) {
                List<ComponentCommandConfig> configs = ComponentCommandConfig.getByGroup(group);
                for (ComponentCommandConfig config : configs) {
                    for (ClusterComponentInstance inst : instances) {
                        if (inst.getComponentType().equals(config.getComponentType())) {
                            steps.add(new ClusterRestartStep(taskId, "STOP_" + inst.getInstanceName(),
                                    "停止 " + inst.getInstanceName(), order++,
                                    inst.getId(), "PENDING", null));
                        }
                    }
                }
            }
        }

        if (mode == RestartMode.FULL_RESTART || mode == RestartMode.START_ONLY) {
            for (String group : ComponentCommandConfig.ComponentGroup.START_GROUP_ORDER) {
                List<ComponentCommandConfig> configs = ComponentCommandConfig.getByGroup(group);
                for (ComponentCommandConfig config : configs) {
                    for (ClusterComponentInstance inst : instances) {
                        if (inst.getComponentType().equals(config.getComponentType())) {
                            steps.add(new ClusterRestartStep(taskId, "START_" + inst.getInstanceName(),
                                    "启动 " + inst.getInstanceName(), order++,
                                    inst.getId(), "PENDING", null));
                        }
                    }
                }
            }
        }

        return steps;
    }

    private void updateStep(Long taskId, String stepKey, String status, String error) {
        ClusterRestartStep step = new ClusterRestartStep();
        step.setTaskId(taskId);
        step.setStepKey(stepKey);
        step.setStatus(status);
        step.setErrorDetail(error);
        step.setFinishedAt(status.equals("SUCCESS") || status.equals("FAILED") ? LocalDateTime.now() : null);
        restartStepMapper.updateByStepKey(step);
    }

    private RestartProgress loadProgressFromDb(Long taskId) {
        ClusterRestartTask task = restartTaskMapper.selectById(taskId);
        if (task == null) return null;

        List<ClusterRestartStep> steps = restartStepMapper.selectByTaskId(taskId);
        RestartProgress progress = new RestartProgress(taskId, steps);
        progress.setCompleted("COMPLETED".equals(task.getStatus()) || "FAILED".equals(task.getStatus()));
        progress.setErrorMessage(task.getErrorDetail());
        return progress;
    }

    public enum RestartMode {
        FULL_RESTART("全量重启（先停止全部，再启动全部）"),
        STOP_ONLY("仅停止全部"),
        START_ONLY("仅启动全部");

        public final String description;
        RestartMode(String description) { this.description = description; }
    }

    @Data
    public static class RestartProgress {
        private Long taskId;
        private List<ClusterRestartStep> steps;
        private volatile boolean completed;
        private volatile boolean cancelled;
        private volatile boolean stopOnError = true;
        private int totalSteps;
        private int completedCount;
        private int failedCount;
        private String errorMessage;

        public RestartProgress(Long taskId, List<ClusterRestartStep> steps) {
            this.taskId = taskId;
            this.steps = new ArrayList<>(steps);
            this.totalSteps = steps.size();
        }

        public synchronized void incrementCompleted() { this.completedCount++; }
        public synchronized void incrementFailed() { this.failedCount++; }

        public int getSuccessCount() { return completedCount - failedCount; }
        public int getProgressPercent() {
            if (totalSteps == 0) return 0;
            return (completedCount + failedCount) * 100 / totalSteps;
        }
    }
}
