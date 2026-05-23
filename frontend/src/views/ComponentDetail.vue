<template>
  <div class="component-detail">
    <!-- 顶部：返回 + 名称 + 状态 + 类型 + 控制 -->
    <div class="detail-header">
      <el-button size="small" @click="$router.back()">← 返回</el-button>
      <span v-if="detail" class="status-dot-big" :class="detail.status==='RUNNING'?'dot-green':'dot-red'"></span>
      <h2 class="detail-title">{{ detail?.instanceName || '加载中...' }}</h2>
      <el-tag v-if="detail" :type="detail.status==='RUNNING'?'success':'danger'" size="small" effect="dark">{{ detail.status }}</el-tag>
      <el-tag v-if="detail" size="small" effect="plain">{{ detail.componentType }}</el-tag>
      <div class="flex-1"></div>
      <el-button type="success" size="small" :disabled="detail?.status==='RUNNING'" @click="ctrl('start')" :loading="ctrlLoading">启动</el-button>
      <el-button type="warning" size="small" :disabled="detail?.status!=='RUNNING'" @click="ctrl('stop')" :loading="ctrlLoading">停止</el-button>
      <el-button size="small" :disabled="detail?.status!=='RUNNING'" @click="ctrl('restart')" :loading="ctrlLoading">重启</el-button>
    </div>

    <div class="detail-grid">
      <!-- 左栏 -->
      <div class="left-col">
        <!-- 基本信息卡片 -->
        <el-card shadow="never" class="mb-3">
          <template #header><span class="font-bold">基本信息</span></template>
          <div v-if="detail" class="info-grid">
            <div class="info-row"><span class="info-label">实例名称</span><span>{{ detail.instanceName }}</span></div>
            <div class="info-row"><span class="info-label">组件类型</span><el-tag size="small">{{ detail.componentType }}</el-tag></div>
            <div class="info-row"><span class="info-label">所在主机</span><span>{{ detail.hostName || '-' }}</span></div>
            <div class="info-row"><span class="info-label">IP 地址</span><span>{{ detail.ipAddress || '-' }}</span></div>
            <div class="info-row"><span class="info-label">安装路径</span><code class="text-xs">{{ detail.homePath || '-' }}</code></div>
            <div class="info-row"><span class="info-label">服务端口</span><span>{{ detail.servicePort || '-' }}</span></div>
            <div class="info-row"><span class="info-label">JMX 端口</span><span>{{ detail.jmxPort || '未配置' }}</span></div>
            <div class="info-row"><span class="info-label">最后检查</span><span class="text-xs">{{ detail.lastCheckTime || '-' }}</span></div>
          </div>
          <el-skeleton v-else :rows="8" animated />
        </el-card>

        <!-- JMX 指标卡片 -->
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center justify-between">
              <span class="font-bold">JMX 指标</span>
              <div class="flex items-center gap-2">
                <span class="text-xs text-gray-400">{{ jmxMetrics.length }} 项</span>
                <el-button size="small" @click="loadJmx" :loading="jmxLoading">刷新</el-button>
              </div>
            </div>
          </template>
          <el-input v-model="jmxSearch" placeholder="搜索指标..." size="small" class="mb-2" clearable />
          <div v-if="filteredJmx.length" class="jmx-list">
            <div v-for="m in filteredJmx" :key="m.bean+'.'+m.name" class="jmx-row">
              <span class="jmx-bean" :title="m.bean">{{ m.bean.split('.').pop() }}</span>
              <span class="jmx-name">{{ m.name }}</span>
              <span class="jmx-value" :class="m.value==='0'?'val-dim':''">{{ m.value }}</span>
            </div>
          </div>
          <div v-else-if="jmxError" class="jmx-error">{{ jmxError }}</div>
          <el-empty v-else-if="!jmxLoading" description="无 JMX 数据" :image-size="50" />
          <el-skeleton v-if="jmxLoading" :rows="5" animated />
        </el-card>
      </div>

      <!-- 右栏：运行日志 -->
      <div class="right-col">
        <el-card shadow="never" style="min-height:600px">
          <template #header>
            <div class="flex items-center justify-between">
              <span class="font-bold">运行日志</span>
              <div class="flex items-center gap-2">
                <el-select v-model="logLines" size="small" style="width:90px">
                  <el-option label="50行" :value="50" />
                  <el-option label="100行" :value="100" />
                  <el-option label="200行" :value="200" />
                  <el-option label="500行" :value="500" />
                </el-select>
                <el-button size="small" @click="loadLogs" :loading="logLoading">刷新</el-button>
              </div>
            </div>
          </template>
          <div v-if="logData.length" class="log-viewer">
            <div class="log-info-bar">
              <span>📁 {{ logInfo?.logPath || '' }}</span>
              <span>｜🖥 {{ logInfo?.hostName || '' }}</span>
              <span>｜📄 {{ logData.length }} 行</span>
            </div>
            <div ref="logContainer" class="log-content" @scroll="onLogScroll">
              <div v-for="(line, i) in logData" :key="i" class="log-line">
                <span class="log-num">{{ i + 1 }}</span>
                <span class="log-text" v-html="highlight(line)"></span>
              </div>
            </div>
          </div>
          <div v-else-if="logError" class="log-error">{{ logError }}</div>
          <el-empty v-else-if="!logLoading" description="加载日志" :image-size="60" />
          <el-skeleton v-if="logLoading" :rows="10" animated />
        </el-card>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import api from '../api'

const route = useRoute()
const cid = route.params.id

const detail = ref(null)
const logData = ref([])
const logInfo = ref(null)
const logError = ref('')
const jmxMetrics = ref([])
const jmxError = ref('')
const jmxSearch = ref('')
const logLines = ref(100)
const logLoading = ref(false)
const jmxLoading = ref(false)
const ctrlLoading = ref(false)
const logContainer = ref(null)

const filteredJmx = computed(() => {
  if (!jmxSearch.value) return jmxMetrics.value
  const k = jmxSearch.value.toLowerCase()
  return jmxMetrics.value.filter(m =>
    m.name.toLowerCase().includes(k) ||
    m.bean.toLowerCase().includes(k) ||
    m.value.toLowerCase().includes(k)
  )
})

onMounted(() => {
  loadDetail()
  loadLogs()
  loadJmx()
})

async function loadDetail() {
  try {
    const res = await api.get(`/api/components/${cid}`)
    detail.value = res.data
  } catch (e) {
    ElMessage.error('加载详情失败')
  }
}

async function loadLogs() {
  logLoading.value = true
  logData.value = []
  logError.value = ''
  try {
    const res = await api.get(`/api/components/${cid}/logs?lines=${logLines.value}`)
    const d = res.data
    logInfo.value = d
    logData.value = d.lines || d.logLines || d.content || []
    if (d.error) logError.value = d.error
    await nextTick()
    if (logContainer.value) logContainer.value.scrollTop = logContainer.value.scrollHeight
  } catch (e) {
    logError.value = '加载失败: ' + (e.message || '未知错误')
  } finally {
    logLoading.value = false
  }
}

async function loadJmx() {
  jmxLoading.value = true
  jmxError.value = ''
  try {
    const res = await api.get(`/api/components/${cid}/jmx`)
    jmxMetrics.value = res.data || []
    if (!jmxMetrics.value.length) jmxError.value = '无 JMX 数据'
  } catch (e) {
    jmxError.value = e.message || 'JMX 连接失败'
  } finally {
    jmxLoading.value = false
  }
}

async function ctrl(action) {
  ctrlLoading.value = true
  try {
    await api.post(`/api/components/${cid}/${action}`)
    ElMessage.success(`${action} 命令已发送`)
    setTimeout(loadDetail, 2000)
  } catch (e) {
    ElMessage.error(`${action} 失败: ${e.message}`)
  } finally {
    ctrlLoading.value = false
  }
}

function onLogScroll(e) {
  const el = e.target
  if (el.scrollHeight - el.scrollTop - el.clientHeight < 50) {
    // near bottom - could implement auto-scroll
  }
}

function highlight(line) {
  if (!line) return ''
  return line
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/\b(ERROR|FATAL)\b/g, '<span class="hl-error">$1</span>')
    .replace(/\b(WARN|WARNING)\b/g, '<span class="hl-warn">$1</span>')
    .replace(/\bINFO\b/g, '<span class="hl-info">$1</span>')
    .replace(/\b(\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}[,\.]\d{3})\b/g, '<span class="hl-time">$1</span>')
}
</script>

<style scoped>
.component-detail {
  padding: 4px;
  color: #e0e0e0;
}
.detail-header {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid rgba(255,255,255,0.06);
}
.status-dot-big {
  width: 10px; height: 10px; border-radius: 50%;
}
.dot-green { background: #5ad8a6; box-shadow: 0 0 6px #5ad8a6; }
.dot-red { background: #f46649; box-shadow: 0 0 6px #f46649; }
.detail-title { font-size: 16px; font-weight: 700; margin: 0; }
.flex-1 { flex: 1; }

.detail-grid { display: grid; grid-template-columns: 340px 1fr; gap: 12px; }

.info-grid { font-size: 13px; }
.info-row { display: flex; padding: 6px 0; border-bottom: 1px solid rgba(255,255,255,0.04); }
.info-label { width: 90px; color: #888; flex-shrink: 0; }

.jmx-list { max-height: 350px; overflow-y: auto; }
.jmx-row {
  display: flex; align-items: center; gap: 8px;
  padding: 4px 0; border-bottom: 1px solid rgba(255,255,255,0.04);
  font-size: 12px;
}
.jmx-bean { color: #888; max-width: 120px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.jmx-name { flex: 1; }
.jmx-value { font-family: monospace; text-align: right; font-weight: 500; color: #5b8ff9; }
.val-dim { color: #555; }
.jmx-error { color: #f46649; font-size: 12px; padding: 12px; }

.log-viewer { font-family: 'Courier New', monospace; font-size: 12px; line-height: 1.7; }
.log-info-bar {
  display: flex; gap: 12px;
  font-size: 11px; color: #888;
  background: rgba(255,255,255,0.03);
  padding: 6px 10px; border-radius: 4px; margin-bottom: 8px;
}
.log-content {
  background: #1e1e1e; border-radius: 4px; padding: 12px;
  max-height: 520px; overflow-y: auto;
}
.log-line { display: flex; gap: 8px; white-space: pre-wrap; word-break: break-all; }
.log-line:hover { background: rgba(255,255,255,0.03); }
.log-num { color: #555; user-select: none; min-width: 36px; text-align: right; flex-shrink: 0; }
.log-text { flex: 1; }
.log-error { color: #f46649; padding: 16px; font-size: 13px; }

:deep(.hl-error) { color: #f46649; font-weight: bold; }
:deep(.hl-warn) { color: #ff9845; }
:deep(.hl-info) { color: #5b8ff9; }
:deep(.hl-time) { color: #5ad8a6; }
</style>
