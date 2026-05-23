package com.hadoop.manager.controller;

import com.hadoop.manager.entity.AlertRecord;
import com.hadoop.manager.entity.AlertRule;
import com.hadoop.manager.mapper.AlertRecordMapper;
import com.hadoop.manager.mapper.AlertRuleMapper;
import com.hadoop.manager.security.CustomUserDetails;
import com.hadoop.manager.util.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertRuleMapper alertRuleMapper;
    private final AlertRecordMapper alertRecordMapper;

    @GetMapping
    public ApiResponse<List<AlertRecord>> listRecords(
            @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "") String level) {
        return ApiResponse.success(alertRecordMapper.selectList(null));
    }

    @GetMapping("/rules")
    public ApiResponse<List<AlertRule>> listRules() {
        return ApiResponse.success(alertRuleMapper.selectList(null));
    }

    @PostMapping("/rules")
    public ApiResponse<AlertRule> createRule(@RequestBody AlertRule rule) {
        rule.setEnabled(1);
        alertRuleMapper.insert(rule);
        return ApiResponse.success(rule);
    }

    @PutMapping("/rules/{id}")
    public ApiResponse<Void> updateRule(@PathVariable Long id, @RequestBody AlertRule rule) {
        rule.setId(id);
        alertRuleMapper.updateById(rule);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/rules/{id}")
    public ApiResponse<Void> deleteRule(@PathVariable Long id) {
        alertRuleMapper.deleteById(id);
        return ApiResponse.success(null);
    }

    @PutMapping("/{id}/acknowledge")
    public ApiResponse<Void> acknowledge(@PathVariable Long id) {
        Long userId = CustomUserDetails.getCurrentUserId();
        alertRecordMapper.acknowledge(id, userId);
        return ApiResponse.success(null);
    }
}
