package com.hadoop.manager.service;

import com.jcraft.jsch.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.pool2.BasePooledObjectFactory;
import org.apache.commons.pool2.PooledObject;
import org.apache.commons.pool2.impl.DefaultPooledObject;
import org.apache.commons.pool2.impl.GenericObjectPool;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class SshExecutorService implements DisposableBean {

    @Value("${hadoop.cluster.monitor.ssh.max-connections:20}")
    private int maxConnections;

    @Value("${hadoop.cluster.monitor.ssh.connect-timeout:5000}")
    private int connectTimeout;

    @Value("${hadoop.cluster.monitor.ssh.socket-timeout:10000}")
    private int socketTimeout;

    private final ConcurrentMap<String, GenericObjectPool<Session>> poolMap = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        log.info("SSHExecutorService initialized, maxConnections={}", maxConnections);
    }

    public CommandResult execute(String host, int port, String user, String password, String command) {
        Session session = null;
        try {
            session = borrowSession(host, port, user, password);
            return doExecute(session, command);
        } catch (Exception e) {
            log.error("SSH execute failed: {}@{}:{} -> [{}]", user, host, port, command, e);
            return new CommandResult(false, "", e.getMessage(), -1);
        } finally {
            if (session != null) {
                returnSession(host, port, user, session);
            }
        }
    }

    public boolean executeAndCheck(String host, int port, String user, String password, String command) {
        CommandResult result = execute(host, port, user, password, command);
        return result.isSuccess();
    }

    public ComponentStatusResult getComponentStatus(String host, int port, String user,
                                                     String password, String componentType,
                                                     String statusCommand) {
        CommandResult result = execute(host, port, user, password, statusCommand);

        if (!result.isSuccess()) {
            return new ComponentStatusResult(false, "UNKNOWN",
                    "SSH failed: " + result.getError(), -1);
        }

        String stdout = result.getStdout().toLowerCase();
        boolean isRunning = stdout.contains("running")
                || stdout.contains("active (running)")
                || stdout.contains("is running")
                || stdout.contains("process running")
                || stdout.contains("started")
                || stdout.contains("pid")
                || (stdout.contains("has been running") && !stdout.contains("not running"));

        String status = isRunning ? "RUNNING" : "STOPPED";

        int pid = -1;
        Pattern pidPattern = Pattern.compile("pid\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pidPattern.matcher(stdout);
        if (matcher.find()) {
            try {
                pid = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ignored) {}
        }

        return new ComponentStatusResult(isRunning, status, result.getStdout().trim(), pid);
    }

    public boolean controlComponent(String host, int port, String user, String password,
                                    String startCommand, String stopCommand, String action) {
        String command;
        switch (action.toUpperCase()) {
            case "START":
                command = startCommand;
                break;
            case "STOP":
                command = stopCommand;
                break;
            case "RESTART":
                command = stopCommand + "; sleep 2; " + startCommand;
                break;
            default:
                log.warn("Unknown control action: {}", action);
                return false;
        }

        CommandResult result = execute(host, port, user, password, command);
        log.info("Component control: action={}, host={}, cmd=[{}], success={}, stdout={}",
                action, host, command, result.isSuccess(),
                result.getStdout().substring(0, Math.min(result.getStdout().length(), 500)));

        return result.isSuccess();
    }

    private Session borrowSession(String host, int port, String user, String password) {
        String poolKey = buildPoolKey(host, port, user);
        GenericObjectPool<Session> pool = poolMap.computeIfAbsent(poolKey, k -> createPool(host, port, user, password));
        try {
            return pool.borrowObject();
        } catch (Exception e) {
            throw new RuntimeException("Failed to borrow SSH session from pool: " + poolKey, e);
        }
    }

    private void returnSession(String host, int port, String user, Session session) {
        String poolKey = buildPoolKey(host, port, user);
        GenericObjectPool<Session> pool = poolMap.get(poolKey);
        if (pool != null) {
            pool.returnObject(session);
        }
    }

    private String buildPoolKey(String host, int port, String user) {
        return user + "@" + host + ":" + port;
    }

    private GenericObjectPool<Session> createPool(String host, int port, String user, String password) {
        GenericObjectPoolConfig<Session> config = new GenericObjectPoolConfig<>();
        config.setMaxTotal(maxConnections);
        config.setMaxIdle(5);
        config.setMinIdle(1);
        config.setTestOnBorrow(true);
        config.setTestWhileIdle(true);
        config.setTimeBetweenEvictionRunsMillis(60000);

        return new GenericObjectPool<>(new BasePooledObjectFactory<Session>() {
            @Override
            public Session create() throws Exception {
                JSch jsch = new JSch();
                Session session = jsch.getSession(user, host, port);
                session.setPassword(password);

                Properties props = new Properties();
                props.put("StrictHostKeyChecking", "no");
                props.put("ConnectTimeout", String.valueOf(connectTimeout));
                session.setConfig(props);
                session.connect(connectTimeout);

                log.debug("SSH session created: {}@{}:{}", user, host, port);
                return session;
            }

            @Override
            public PooledObject<Session> wrap(Session session) {
                return new DefaultPooledObject<>(session);
            }

            @Override
            public boolean validateObject(PooledObject<Session> p) {
                return p.getObject().isConnected();
            }

            @Override
            public void destroyObject(PooledObject<Session> p) {
                p.getObject().disconnect();
            }
        }, config);
    }

    private CommandResult doExecute(Session session, String command) {
        ChannelExec channel = null;
        try {
            channel = (ChannelExec) session.openChannel("exec");
            channel.setCommand(command);
            channel.setInputStream(null);

            StringBuilder stdout = new StringBuilder();
            StringBuilder stderr = new StringBuilder();

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(channel.getInputStream(), "UTF-8"));
            BufferedReader errorReader = new BufferedReader(
                    new InputStreamReader(channel.getErrStream(), "UTF-8"));

            channel.connect(socketTimeout);

            String line;
            while ((line = reader.readLine()) != null) {
                stdout.append(line).append("\n");
            }
            while ((line = errorReader.readLine()) != null) {
                stderr.append(line).append("\n");
            }

            while (!channel.isClosed()) {
                TimeUnit.MILLISECONDS.sleep(100);
            }

            int exitCode = channel.getExitStatus();
            return new CommandResult(exitCode == 0, stdout.toString(), stderr.toString(), exitCode);

        } catch (Exception e) {
            return new CommandResult(false, "", e.getMessage(), -1);
        } finally {
            if (channel != null && channel.isConnected()) {
                channel.disconnect();
            }
        }
    }

    @Override
    public void destroy() {
        poolMap.forEach((key, pool) -> pool.close());
        log.info("SSHExecutorService destroyed, all connection pools closed");
    }

    @Data
    @AllArgsConstructor
    public static class CommandResult {
        private boolean success;
        private String stdout;
        private String error;
        private int exitCode;
    }

    @Data
    @AllArgsConstructor
    public static class ComponentStatusResult {
        private boolean running;
        private String status;
        private String rawOutput;
        private int pid;
    }
}
