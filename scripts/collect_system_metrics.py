#!/usr/bin/env python3
"""通过 SSH 采集各节点真实系统指标（防盗版转义）"""
import subprocess, time, sys

import mysql.connector

HOSTS = {
    1: ("master", "192.168.2.109"),
    2: ("cdh02",  "192.168.2.110"),
    3: ("cdh03",  "192.168.2.111"),
}
DB = {"host":"192.168.2.131","user":"root","password":"qq981997@.","database":"hadoop_manager"}
SSH_BASE = ["ssh", "-o", "StrictHostKeyChecking=no", "-o", "ConnectTimeout=5", "-o", "BatchMode=yes"]

def ssh(ip, cmd):
    """用参数列表方式避免 shell 转义问题"""
    try:
        r = subprocess.run(SSH_BASE + ["root@" + ip, cmd], capture_output=True, text=True, timeout=15)
        return r.stdout.strip() if r.returncode == 0 else None
    except:
        return None

def run():
    results = []
    for hid, (name, ip) in HOSTS.items():
        # CPU: top 采样 1 秒，取 idle 反算
        cpu_str = ssh(ip, "top -bn2 -d0.5 | grep Cpu | tail -1 | awk '{printf \"%.1f\", 100-$8}'")
        # MEM: free
        mem_str = ssh(ip, "free -m | awk '/Mem:/ {printf \"%.1f\", $3/$2*100}'")
        # DISK: df
        disk_str = ssh(ip, "df -h / | tail -1 | awk '{print $5}' | cut -d% -f1")

        cpu = float(cpu_str) if cpu_str else 0.0
        mem = float(mem_str) if mem_str else 0.0
        disk = float(disk_str) if disk_str else 0.0

        # 写入数据库
        conn = mysql.connector.connect(**DB)
        cur = conn.cursor()
        now = time.strftime('%Y-%m-%d %H:%M:%S')
        for k, v in [("cpu_usage",cpu),("mem_usage",mem),("disk_usage_pct",disk)]:
            cur.execute(
                "INSERT INTO monitor_metrics_realtime (host_id,metric_key,metric_value,metric_unit,collected_at) VALUES (%s,%s,%s,%s,%s)",
                (hid, k, v, "%", now))
        conn.commit()
        cur.close()
        conn.close()
        results.append(f"{name}: cpu={cpu:.1f}% mem={mem:.1f}% disk={disk:.1f}%")
    print(" | ".join(results), flush=True)

if __name__ == "__main__":
    run()
