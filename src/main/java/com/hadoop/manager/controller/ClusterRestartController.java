package com.hadoop.manager.controller;

import com.hadoop.manager.entity.ClusterRestartTask;
import com.hadoop.manager.mapper.ClusterRestartTaskMapper;
import com.hadoop.manager.service.ClusterRestartService;
import com.hadoop.manager.util.ApiResponse;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/cluster")
@RequiredArgsConstructor
public class ClusterRestartController {

    private final ClusterRestartService restartService;
    private final ClusterRestartTaskMapper restartTaskMapper;

    @PostMapping("/restart")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUSTER_ADMIN')")
    public ApiResponse<RestartSubmitResponse> submitRestart(@RequestBody RestartSubmitRequest request) {
        ClusterRestartService.RestartMode mode;
        try {
            mode = ClusterRestartService.RestartMode.valueOf(request.getMode());
        } catch (IllegalArgumentException e) {
            return ApiResponse.badRequest("无效模式: " + request.getMode());
        }
        Long taskId = restartService.submitRestartTask("admin", mode);
        return ApiResponse.success(new RestartSubmitResponse(taskId, mode.name()));
    }

    @GetMapping("/restart/{taskId}/progress")
    public ApiResponse<ClusterRestartService.RestartProgress> getProgress(@PathVariable Long taskId) {
        ClusterRestartService.RestartProgress progress = restartService.getProgress(taskId);
        if (progress == null) return ApiResponse.error(404, "任务不存在");
        return ApiResponse.success(progress);
    }

    @PostMapping("/restart/{taskId}/cancel")
    public ApiResponse<Void> cancelRestart(@PathVariable Long taskId) {
        restartService.cancelTask(taskId);
        return ApiResponse.success(null);
    }

    @GetMapping("/restart/history")
    public ApiResponse selectRecent(@RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.success(restartTaskMapper.selectRecent(limit));
    }

    @GetMapping("/health")
    public ApiResponse<HealthSummary> getHealth() {
        HealthSummary hs = new HealthSummary();
        hs.setHealthStatus("HEALTHY");
        hs.setTotalComponents(20);
        hs.setRunningComponents(18);
        return ApiResponse.success(hs);
    }

    @Data public static class RestartSubmitRequest { private String mode = "FULL_RESTART"; }
    @Data @AllArgsConstructor public static class RestartSubmitResponse { private Long taskId; private String mode; }
    @Data public static class HealthSummary { private int totalComponents; private int runningComponents; private int stoppedComponents; private String healthStatus; }
}
