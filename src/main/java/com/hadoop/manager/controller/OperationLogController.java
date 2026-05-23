package com.hadoop.manager.controller;
import com.hadoop.manager.entity.SysOperationLog;
import com.hadoop.manager.mapper.SysOperationLogMapper;
import com.hadoop.manager.util.ApiResponse;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController
@RequestMapping("/api/operation-logs")
@RequiredArgsConstructor
public class OperationLogController {
    private final SysOperationLogMapper logMapper;
    @GetMapping
    public ApiResponse<List<SysOperationLog>> list() {
        return ApiResponse.success(logMapper.selectList(
            new LambdaQueryWrapper<SysOperationLog>().orderByDesc(SysOperationLog::getCreatedAt)));
    }
}
