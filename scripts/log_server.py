#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
轻量日志 HTTP Server — Python 2/3 兼容
部署到每个 Hadoop 节点，端口 19999
"""
import sys
import json
import os
import subprocess
try:
    from http.server import HTTPServer, BaseHTTPRequestHandler
    from urllib.parse import urlparse, parse_qs
except ImportError:
    from BaseHTTPServer import HTTPServer, BaseHTTPRequestHandler
    from urlparse import urlparse, parse_qs

HOSTNAME = os.uname()[1]
PORT = 19999

LOG_PATHS = {
    "NAMENODE": "/usr/local/hadoop/logs/hadoop-{user}-namenode-{host}.log",
    "DATANODE": "/usr/local/hadoop/logs/hadoop-{user}-datanode-{host}.log",
    "JOURNALNODE": "/usr/local/hadoop/logs/hadoop-{user}-journalnode-{host}.log",
    "RESOURCEMANAGER": "/usr/local/hadoop/logs/yarn-{user}-resourcemanager-{host}.log",
    "NODEMANAGER": "/usr/local/hadoop/logs/yarn-{user}-nodemanager-{host}.log",
    "MAPREDUCE_HISTORYSERVER": "/usr/local/hadoop/logs/mapred-{user}-historyserver-{host}.log",
    "HBASE_MASTER": "/usr/local/hbase/logs/hbase-{user}-master-{host}.log",
    "HBASE_REGIONSERVER": "/usr/local/hbase/logs/hbase-{user}-regionserver-{host}.log",
    "HIVESERVER2": "/usr/local/hive/logs/hive.log",
    "HIVE_METASTORE": "/usr/local/hive/logs/hive-metastore.log",
    "ZOOKEEPER": "/usr/local/zookeeper/logs/zookeeper-{user}-server-{host}.log",
    "SPARK_MASTER": "/usr/local/spark/logs/spark-{user}-org.apache.spark.deploy.master.Master-1-{host}.out",
    "SPARK_WORKER": "/usr/local/spark/logs/spark-{user}-org.apache.spark.deploy.worker.Worker-1-{host}.out",
    "SPARK_HISTORYSERVER": "/usr/local/spark/logs/spark-{user}-org.apache.spark.deploy.history.HistoryServer-1-{host}.out",
    "FLINK_JOBMANAGER": "/usr/local/flink/log/flink-{user}-standalonesession-0-{host}.log",
    "FLINK_TASKMANAGER": "/usr/local/flink/log/flink-{user}-taskexecutor-0-{host}.log",
}

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        parsed = urlparse(self.path)
        params = parse_qs(parsed.query)
        path = parsed.path

        if path == "/ping":
            return self.ok({"status": "ok", "host": HOSTNAME})

        elif path == "/logs":
            comp = (params.get("component") or [None])[0]
            lines = int((params.get("lines") or [100])[0])
            lines = max(10, min(lines, 2000))
            if not comp:
                return self.err("no component param")
            log_path = self._resolve(comp)
            if not log_path:
                return self.err("unknown component: " + comp)
            if not os.path.exists(log_path):
                return self.err("log not found: " + log_path)
            try:
                proc = subprocess.Popen(
                    ["tail", "-n", str(lines), log_path],
                    stdout=subprocess.PIPE, stderr=subprocess.PIPE)
                out, _ = proc.communicate()
                content = out.decode("utf-8", errors="replace").splitlines()
                return self.ok({
                    "host": HOSTNAME, "component": comp,
                    "path": log_path, "total_lines": len(content),
                    "lines": content
                })
            except Exception as e:
                return self.err(str(e))
        else:
            self.send_error(404)

    def _resolve(self, comp):
        tpl = LOG_PATHS.get(comp.upper())
        if not tpl:
            return None
        return tpl.format(user="hadoop", host=HOSTNAME)

    def ok(self, data):
        body = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def err(self, msg):
        return self.ok({"error": msg})

    def log_message(self, fmt, *args):
        pass

if __name__ == "__main__":
    server = HTTPServer(("0.0.0.0", PORT), Handler)
    sys.stdout.write("Log Server starting on %s:%d\n" % (HOSTNAME, PORT))
    sys.stdout.flush()
    server.serve_forever()
