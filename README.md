# Hadoop 集群管理系统 🦞

基于 Spring Boot 2.7 + Vue 3 的企业级 Hadoop 集群管理平台。

## 技术栈

**后端：**
- Spring Boot 2.7.18 + Spring Security + JWT
- MyBatis-Plus + MySQL
- Redis + Hive JDBC
- SSH (JSch) + OSHI 系统监控

**前端：**
- Vue 3 + Vue Router (History 模式)
- Element Plus UI
- Axios + ECharts

## 快速部署

```bash
# 1. 构建前端
cd frontend
npm install && npm run build

# 2. 构建后端
cd ..
mvn package -DskipTests

# 3. 启动
java -jar target/hadoop-cluster-manager-1.0.0.jar
```

默认地址：`http://localhost:8080`
默认账号：`admin / admin123`

## 功能模块

| 模块 | 说明 |
|------|------|
| 集群节点管理 | SSH 远程管理 Hadoop 节点 |
| Hive 元数据 | 直读 Metastore MySQL，毫秒级查询库/表/字段 |
| 实时监控 | ECharts 仪表盘，5s 采集周期 |
| 用户权限 | RBAC 模型 + 字段级权限 + 脱敏 |
| 告警管理 | 自定义规则 + 邮件通知 |
| 操作审计 | 全量操作日志记录 |
| 滑块验证码 | 自定义拼图验证码，防暴力登录 |

## 配置说明

数据库、Redis、Hive 连接等配置在 `src/main/resources/application.yml` 中。

关键配置项：

```yaml
# Hive 元数据库（Metastore MySQL）
hive.metastore.jdbc-url: jdbc:mysql://<host>:3306/hive
hive.metastore.jdbc-user: root
hive.metastore.jdbc-password: <password>

# HiveServer2（数据预览用）
hive.server2.jdbc-url: jdbc:hive2://<host>:10000/
```
