<template>
  <el-container style="height:100vh;background:#f5f7fa">
    <el-aside width="200px" style="background:#fff;border-right:1px solid #e8e8e8">
      <div style="height:56px;display:flex;align-items:center;padding:0 20px;border-bottom:1px solid #e8e8e8">
        <span style="color:#409eff;font-size:20px;font-weight:700">HDP</span>
        <span style="color:#909399;font-size:12px;margin-left:6px">Manager</span>
      </div>
      <el-menu :default-active="currentRoute" router
        background-color="#fff" text-color="#606266" active-text-color="#409eff">
        <el-menu-item index="/monitor"><el-icon><Monitor /></el-icon><span>监控面板</span></el-menu-item>
        <el-menu-item index="/users"><el-icon><User /></el-icon><span>用户管理</span></el-menu-item>
        <el-menu-item index="/alerts"><el-icon><WarningFilled /></el-icon><span>告警管理</span></el-menu-item>
        <el-menu-item index="/hive"><el-icon><DataBoard /></el-icon><span>元数据管理</span></el-menu-item>
        <el-menu-item index="/nodes"><el-icon><Monitor /></el-icon><span>集群节点</span></el-menu-item>
        <el-menu-item index="/audit"><el-icon><List /></el-icon><span>审计日志</span></el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header style="height:48px;background:#fff;border-bottom:1px solid #e8e8e8;display:flex;align-items:center;justify-content:flex-end;padding:0 20px">
        <el-dropdown @command="handleCmd" trigger="click">
          <span style="cursor:pointer;display:flex;align-items:center;gap:6px;color:#606266;font-size:13px">
            <el-icon><User /></el-icon> 管理员 <el-icon><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>
      <el-main style="background:#f5f7fa;padding:16px 20px;overflow-y:auto">
        <router-view />
        <IdleTimer />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { Monitor, User, WarningFilled, ArrowDown, DataBoard, List } from '@element-plus/icons-vue'
import IdleTimer from '../components/IdleTimer.vue'
const router = useRouter()
const route = useRoute()
const currentRoute = computed(() => route.path)
function handleCmd(cmd) {
  if (cmd === 'logout') { localStorage.removeItem('token'); router.push('/login') }
}
</script>
<style>body{margin:0;background:#f5f7fa;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,sans-serif}.el-menu{border-right:none!important}</style>
