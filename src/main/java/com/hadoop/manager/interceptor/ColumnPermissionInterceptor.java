package com.hadoop.manager.interceptor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 字段权限拦截器（简化版 — 生产环境需配置为 MyBatis Plugin）
 *
 * 完整版参见设计文档 design/hadoop-cluster-management/ 中的版本。
 * 此处仅保留权限变更事件监听骨架，实际 SQL 拦截通过
 * MyBatis Interceptor 配置 + @Bean 方式注入避免循环引用。
 */
@Slf4j
@Component
public class ColumnPermissionInterceptor {

    @EventListener
    public void onPermissionChange(com.hadoop.manager.event.PermissionChangeEvent event) {
        log.info("权限变更事件: userId={}, roleId={}", event.getUserId(), event.getRoleId());
    }
}
