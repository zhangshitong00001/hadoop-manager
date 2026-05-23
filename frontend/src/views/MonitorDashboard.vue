<template>
  <div>
    <!-- 顶部 -->
    <div class="flex items-center justify-between mb-4">
      <div class="flex items-center gap-3">
        <h2 class="text-lg font-bold" style="margin:0;color:#303133">集群监控</h2>
        <el-tag :type="healthStatus==='HEALTHY'?'success':'danger'" size="small" effect="light">{{ healthStatus==='HEALTHY'?'正常':'异常' }}</el-tag>
        <span class="text-xs" style="color:#909399">{{ now }}</span>
      </div>
      <div class="flex items-center gap-2">
        <el-switch v-model="autoRefresh" size="small" active-text="自动" inactive-text="手动" />
        <el-button size="small" type="primary" @click="loadAll" :loading="loading" :icon="Refresh">刷新</el-button>
      </div>
    </div>

    <!-- 指标卡片行 -->
    <el-row :gutter="16" class="mb-4">
      <el-col :span="4" v-for="c in cards" :key="c.label">
        <el-card shadow="light" :body-style="{padding:'16px'}">
          <div class="text-xs" style="color:#909399;margin-bottom:4px">{{ c.label }}</div>
          <div class="text-2xl font-bold" :style="{color:c.color}">{{ c.value }}</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 主体 -->
    <el-row :gutter="16">
      <el-col :span="17">
        <el-card shadow="light">
          <template #header>
            <div class="flex items-center justify-between">
              <span class="font-bold" style="color:#303133">组件列表 ({{ comps.length }})</span>
              <div class="flex items-center gap-2">
                <el-radio-group v-model="groupMode" size="small">
                  <el-radio-button value="type">按类型</el-radio-button>
                  <el-radio-button value="host">按主机</el-radio-button>
                </el-radio-group>
                <el-input v-model="search" placeholder="搜索组件..." size="small" style="width:150px" clearable />
              </div>
            </div>
          </template>
          <div style="max-height:560px;overflow-y:auto">
            <!-- 按类型 -->
            <div v-if="groupMode==='type'">
              <div v-for="g in groups" :key="g.name" class="mb-4">
                <div class="flex items-center gap-2 mb-2">
                  <span style="color:#606266;font-size:13px;font-weight:600">{{ g.name }}</span>
                  <el-tag size="small" type="info" effect="plain">{{ g.items.length }}个</el-tag>
                </div>
                <div style="display:grid;grid-template-columns:repeat(auto-fill,minmax(180px,1fr));gap:8px">
                  <div v-for="item in g.items" :key="item.id"
                    @click="$router.push('/monitor/component/'+item.id)"
                    style="border:1px solid #e8e8e8;border-radius:8px;padding:10px 14px;cursor:pointer;background:#fff;transition:box-shadow .2s"
                    @mouseenter="$event.target.style.boxShadow='0 2px 8px rgba(0,0,0,0.08)'"
                    @mouseleave="$event.target.style.boxShadow='none'">
                    <div class="flex items-center gap-2">
                      <span :style="{color:item.status==='RUNNING'?'#67c23a':'#f56c6c',fontSize:'12px'}">{{ item.status==='RUNNING'?'●':'○' }}</span>
                      <span style="color:#303133;font-size:13px;font-weight:500">{{ item.instanceName }}</span>
                    </div>
                    <div style="color:#909399;font-size:11px;margin-top:4px">{{ item.hostName||'-' }} · {{ item.servicePort||'-' }}</div>
                  </div>
                </div>
              </div>
            </div>
            <!-- 按主机 -->
            <div v-else>
              <div v-for="g in hostGroups" :key="g.name" class="mb-3">
                <div style="color:#606266;font-size:13px;font-weight:600;margin-bottom:8px">{{ g.name }}</div>
                <el-table :data="g.items" size="small" stripe @row-click="r=>$router.push('/monitor/component/'+r.id)" style="cursor:pointer">
                  <el-table-column label="实例" min-width="150">
                    <template #default="{row}">
                      <span :style="{color:row.status==='RUNNING'?'#67c23a':'#f56c6c',marginRight:'6px'}">{{ row.status==='RUNNING'?'●':'○' }}</span>
                      {{ row.instanceName }}
                    </template>
                  </el-table-column>
                  <el-table-column prop="componentType" label="类型" width="120" />
                  <el-table-column prop="status" label="状态" width="80">
                    <template #default="{row}">
                      <el-tag :type="row.status==='RUNNING'?'success':'danger'" size="small" effect="light">{{ row.status }}</el-tag>
                    </template>
                  </el-table-column>
                </el-table>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>

      <el-col :span="7">
        <!-- 主机负载 -->
        <el-card shadow="light" class="mb-3">
          <template #header><span style="color:#303133;font-weight:600">主机负载</span></template>
          <div v-for="(h,i) in hosts" :key="h.id" class="mb-3">
            <div class="flex items-center justify-between mb-1">
              <span style="color:#303133;font-size:13px;font-weight:500">{{ h.hostName }}</span>
              <span style="color:#909399;font-size:11px">{{ h.ipAddress }}</span>
            </div>
            <div class="mb-1">
              <div class="flex justify-between text-xs mb-1" style="color:#909399"><span>CPU</span><span :style="{color:pctColor(h.cpuUsage)}">{{ (h.cpuUsage||0).toFixed(1) }}%</span></div>
              <el-progress :percentage="Math.min(h.cpuUsage||0,100)" :color="pctColor(h.cpuUsage)" :stroke-width="6" />
            </div>
            <div class="mb-1">
              <div class="flex justify-between text-xs mb-1" style="color:#909399"><span>内存</span><span :style="{color:pctColor(h.memUsage)}">{{ (h.memUsage||0).toFixed(1) }}%</span></div>
              <el-progress :percentage="Math.min(h.memUsage||0,100)" :color="pctColor(h.memUsage)" :stroke-width="6" />
            </div>
            <div>
              <div class="flex justify-between text-xs mb-1" style="color:#909399"><span>磁盘</span><span :style="{color:pctColor(h.diskUsage)}">{{ (h.diskUsage||0).toFixed(1) }}%</span></div>
              <el-progress :percentage="Math.min(h.diskUsage||0,100)" :color="pctColor(h.diskUsage)" :stroke-width="6" />
            </div>
          </div>
        </el-card>

        <!-- 集群控制 -->
        <el-card shadow="light" class="mb-3">
          <template #header><span style="color:#303133;font-weight:600">集群控制</span></template>
          <div class="flex flex-col gap-2">
            <el-button size="small" type="danger" plain @click="clusterAction('STOP_ONLY')">■ 一键停止</el-button>
            <el-button size="small" type="success" plain @click="clusterAction('START_ONLY')">▶ 一键启动</el-button>
            <el-button size="small" type="warning" plain @click="clusterAction('FULL_RESTART')">⟳ 重启集群</el-button>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import api from '../api'

const comps = ref([])
const hosts = ref([])
const healthStatus = ref('UNKNOWN')
const loading = ref(false)
const autoRefresh = ref(true)
const search = ref('')
const groupMode = ref('type')
const now = ref('')
let timer, clock

const cards = computed(() => [
  { label:'总组件', value:comps.value.length, color:'#409eff' },
  { label:'运行中', value:runCount.value, color:'#67c23a' },
  { label:'已停止', value:comps.value.length-runCount.value, color:'#f56c6c' },
  { label:'主机数', value:hosts.value.length, color:'#909399' },
  { label:'健康', value:healthStatus.value, color:healthStatus.value==='HEALTHY'?'#67c23a':'#f56c6c' },
])
const runCount = computed(() => comps.value.filter(c=>c.status==='RUNNING').length)

const groups = computed(() => {
  const m = {}
  for (const c of comps.value) {
    if (search.value && !c.instanceName.toLowerCase().includes(search.value) && !c.componentType.toLowerCase().includes(search.value)) continue
    if (!m[c.componentType]) m[c.componentType] = { name: c.componentType, items: [] }
    m[c.componentType].items.push(c)
  }
  return Object.values(m).sort((a,b)=>b.items.length-a.items.length)
})
const hostGroups = computed(() => {
  const m = {}
  for (const c of comps.value) {
    const h = c.hostName || '未知'
    if (search.value && !c.instanceName.toLowerCase().includes(search.value) && !c.componentType.toLowerCase().includes(search.value)) continue
    if (!m[h]) m[h] = { name: h, items: [] }
    m[h].items.push(c)
  }
  return Object.values(m)
})

onMounted(() => {
  loadAll()
  clock = setInterval(() => { now.value = new Date().toLocaleTimeString() }, 1000)
  timer = setInterval(() => { if (autoRefresh.value) loadAll() }, 10000)
})
onUnmounted(() => { clearInterval(timer); clearInterval(clock) })

async function loadAll() {
  loading.value = true
  try {
    const [cr, hr, ov] = await Promise.all([
      api.get('/api/components'),
      api.get('/api/monitor/hosts'),
      api.get('/api/cluster/health'),
    ])
    comps.value = cr.data || []
    hosts.value = hr.data || []
    healthStatus.value = ov.data?.healthStatus || 'UNKNOWN'
  } catch (e) { console.error(e) }
  finally { loading.value = false }
}

async function clusterAction(mode) {
  try { await api.post('/api/cluster/restart', { mode }); ElMessage.success('已提交') }
  catch (e) { ElMessage.error(e.message) }
}

function pctColor(v) { if(!v||v<60)return '#67c23a'; if(v<80)return '#e6a23c'; return '#f56c6c' }
</script>