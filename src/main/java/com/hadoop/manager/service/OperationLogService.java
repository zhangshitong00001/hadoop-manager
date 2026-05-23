package com.hadoop.manager.service;

import com.hadoop.manager.entity.SysOperationLog;
import com.hadoop.manager.mapper.SysOperationLogMapper;
import com.hadoop.manager.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpServletRequest;

@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogService {

    private final SysOperationLogMapper logMapper;

    public void log(String operation, String targetType, Long targetId, String detail, String status) {
        SysOperationLog l = new SysOperationLog();
        l.setUserId(CustomUserDetails.getCurrentUserId());
        l.setOperation(operation);
        l.setTargetType(targetType);
        l.setTargetId(targetId);
        l.setDetail(detail);
        l.setStatus(status);
        logMapper.insert(l);
    }

    public void logSuccess(String operation, String targetType, Long targetId, String detail) {
        log(operation, targetType, targetId, detail, "SUCCESS");
    }

    public void logFail(String operation, String targetType, Long targetId, String detail) {
        log(operation, targetType, targetId, detail, "FAILED");
    }
}
