<template>
  <div>
    <div class="flex items-center justify-between mb-4">
      <h2 class="text-lg font-bold" style="margin:0;color:#303133">集群节点</h2>
      <el-button size="small" type="primary" @click="loadData">刷新</el-button>
    </div>
    <el-row :gutter="16">
      <el-col :span="8" v-for="h in hosts" :key="h.id" class="mb-4">
        <el-card shadow="light">
          <div class="flex items-center justify-between mb-3">
            <div>
              <span style="font-size:16px;font-weight:600">{{ h.hostName }}</span>
              <el-tag :type="h.status==='ONLINE'?'success':'danger'" size="small" effect="light" class="ml-2">{{ h.status }}</el-tag>
            </div>
            <span style="color:#909399;font-size:12px">{{ h.ipAddress }}</span>
          </div>
          <div class="mb-2">
            <div class="flex justify-between text-xs mb-1" style="color:#909399"><span>CPU</span><span :style="{color:pctColor(h.cpuUsage)}">{{ (h.cpuUsage||0).toFixed(1) }}%</span></div>
            <el-progress :percentage="Math.min(h.cpuUsage||0,100)" :color="pctColor(h.cpuUsage)" :stroke-width="8" />
          </div>
          <div class="mb-2">
            <div class="flex justify-between text-xs mb-1" style="color:#909399"><span>内存</span><span :style="{color:pctColor(h.memUsage)}">{{ (h.memUsage||0).toFixed(1) }}%</span></div>
            <el-progress :percentage="Math.min(h.memUsage||0,100)" :color="pctColor(h.memUsage)" :stroke-width="8" />
          </div>
          <div class="mb-2">
            <div class="flex justify-between text-xs mb-1" style="color:#909399"><span>磁盘</span><span :style="{color:pctColor(h.diskUsage)}">{{ (h.diskUsage||0).toFixed(1) }}%</span></div>
            <el-progress :percentage="Math.min(h.diskUsage||0,100)" :color="pctColor(h.diskUsage)" :stroke-width="8" />
          </div>
          <el-divider class="my-2" />
          <div style="color:#909399;font-size:12px;line-height:1.8">
            <div>系统: {{ h.osType || '-' }}</div>
            <div>CPU核心: {{ h.cpuCores || '-' }}</div>
            <div>内存: {{ (h.memoryGb||0).toFixed(0) }} GB</div>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>
<script setup>
import { ref, onMounted } from 'vue'
import api from '../api'
const hosts = ref([])
onMounted(() => loadData())
async function loadData() {
  try { const r = await api.get('/api/monitor/hosts'); hosts.value = r.data || [] }
  catch(e) { console.error(e) }
}
function pctColor(v) { if(!v||v<60)return '#67c23a'; if(v<80)return '#e6a23c'; return '#f56c6c' }
</script>
