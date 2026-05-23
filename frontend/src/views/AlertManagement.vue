<template>
  <div class="alert-management">
    <!-- TAB 切换 -->
    <el-tabs v-model="activeTab">
      <el-tab-pane label="告警记录" name="records" />
      <el-tab-pane label="告警规则" name="rules" />
    </el-tabs>

    <!-- 告警记录 -->
    <div v-show="activeTab === 'records'">
      <div class="flex justify-between items-center mb-3">
        <div class="flex gap-2">
          <el-select v-model="statusFilter" placeholder="状态过滤" size="small" style="width:130px" clearable>
            <el-option label="全部" value="" />
            <el-option label="告警中" value="FIRING" />
            <el-option label="已确认" value="ACKNOWLEDGED" />
            <el-option label="已恢复" value="RESOLVED" />
          </el-select>
          <el-select v-model="levelFilter" placeholder="级别过滤" size="small" style="width:130px" clearable>
            <el-option label="全部" value="" />
            <el-option label="严重" value="CRITICAL" />
            <el-option label="警告" value="WARNING" />
            <el-option label="信息" value="INFO" />
          </el-select>
        </div>
        <el-button size="small" @click="loadAlertRecords">刷新</el-button>
      </div>

      <el-table :data="alertRecords" stripe v-loading="recordLoading" style="width: 100%">
        <el-table-column prop="ruleName" label="规则名称" min-width="160" />
        <el-table-column label="级别" width="80">
          <template #default="{ row }">
            <el-tag :type="row.level==='CRITICAL'?'danger':row.level==='WARNING'?'warning':'info'" size="small">
              {{ row.level==='CRITICAL'?'严重':row.level==='WARNING'?'警告':'信息' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="metricKey" label="指标" width="150" />
        <el-table-column label="触发值" width="100">
          <template #default="{ row }">
            <span class="trigger-value">{{ row.triggerValue }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="threshold" label="阈值" width="80" />
        <el-table-column prop="hostName" label="主机" width="140" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="firedAt" label="触发时间" width="170" />
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small"
                       :disabled="row.status !== 'FIRING'"
                       @click="handleAcknowledge(row)">
              确认
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 告警规则 -->
    <div v-show="activeTab === 'rules'">
      <div class="flex justify-between items-center mb-3">
        <span class="font-bold">告警规则配置</span>
        <el-button type="primary" size="small" @click="showRuleDialog = true">
          + 新建规则
        </el-button>
      </div>

      <el-table :data="alertRules" stripe v-loading="ruleLoading" style="width: 100%">
        <el-table-column prop="ruleName" label="规则名称" min-width="160" />
        <el-table-column prop="metricKey" label="指标" width="140" />
        <el-table-column label="条件" width="120">
          <template #default="{ row }">
            <span>{{ comparatorLabel(row.comparator) }}</span>
            <span class="threshold-value">{{ row.threshold }}</span>
          </template>
        </el-table-column>
        <el-table-column label="持续" width="80">
          <template #default="{ row }">{{ row.durationSeconds }}s</template>
        </el-table-column>
        <el-table-column label="级别" width="80">
          <template #default="{ row }">
            <el-tag :type="row.level==='CRITICAL'?'danger':row.level==='WARNING'?'warning':'info'" size="small">
              {{ row.level }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="通知方式" width="120">
          <template #default="{ row }">
            <el-tag v-for="ch in (row.notifyChannels || [])" :key="ch" size="small" class="mr-1">
              {{ ch }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="enabled" label="启用" width="70">
          <template #default="{ row }">
            <el-switch :model-value="row.enabled" :loading="row._toggling"
                       @change="toggleRule(row)" size="small" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-button link type="danger" size="small" @click="handleDeleteRule(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 新建告警规则对话框 -->
    <el-dialog v-model="showRuleDialog" title="新建告警规则" width="600px">
      <el-form :model="ruleForm" label-width="130px">
        <el-form-item label="规则名称" required>
          <el-input v-model="ruleForm.ruleName" placeholder="如: 磁盘使用率过高" />
        </el-form-item>
        <el-form-item label="监控指标" required>
          <el-select v-model="ruleForm.metricKey" style="width:100%">
            <el-option label="CPU 使用率 (cpu_usage)" value="cpu_usage" />
            <el-option label="内存使用率 (mem_usage)" value="mem_usage" />
            <el-option label="磁盘使用率 (disk_usage_pct)" value="disk_usage_pct" />
            <el-option label="HDFS 读速率 (hdfs_read_rate)" value="hdfs_read_rate" />
            <el-option label="HDFS 写速率 (hdfs_write_rate)" value="hdfs_write_rate" />
            <el-option label="HBase 读请求率 (hbase_read_req_rate)" value="hbase_read_req_rate" />
            <el-option label="HBase 写请求率 (hbase_write_req_rate)" value="hbase_write_req_rate" />
          </el-select>
        </el-form-item>
        <el-form-item label="条件" required>
          <el-select v-model="ruleForm.comparator" style="width:120px" class="mr-2">
            <el-option label=">" value="GREATER_THAN" />
            <el-option label=">=" value="GREATER_EQUAL" />
            <el-option label="<" value="LESS_THAN" />
            <el-option label="<=" value="LESS_EQUAL" />
            <el-option label="=" value="EQUAL" />
          </el-select>
          <el-input-number v-model="ruleForm.threshold" :min="0" :max="10000" :step="1" />
        </el-form-item>
        <el-form-item label="持续(秒)" required>
          <el-input-number v-model="ruleForm.durationSeconds" :min="10" :max="3600" :step="10" />
          <span class="text-gray-400 text-sm ml-2">指标连续超过阈值N秒后触发</span>
        </el-form-item>
        <el-form-item label="告警级别" required>
          <el-radio-group v-model="ruleForm.level">
            <el-radio label="INFO">信息</el-radio>
            <el-radio label="WARNING">警告</el-radio>
            <el-radio label="CRITICAL">严重</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="通知方式">
          <el-checkbox-group v-model="ruleForm.notifyChannels">
            <el-checkbox label="EMAIL">邮件</el-checkbox>
            <el-checkbox label="DINGTALK">钉钉</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showRuleDialog = false">取消</el-button>
        <el-button type="primary" :loading="savingRule" @click="handleCreateRule">
          创建
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '../api'

const activeTab = ref('records')

const alertRecords = ref([])
const recordLoading = ref(false)
const statusFilter = ref('')
const levelFilter = ref('')

const alertRules = ref([])
const ruleLoading = ref(false)
const showRuleDialog = ref(false)
const savingRule = ref(false)
const ruleForm = ref({
  ruleName: '', metricKey: '', comparator: 'GREATER_THAN',
  threshold: 85, durationSeconds: 120, level: 'WARNING',
  notifyChannels: ['EMAIL']
})

onMounted(() => {
  loadAlertRecords()
  loadAlertRules()
})

watch([statusFilter, levelFilter], () => {
  loadAlertRecords()
})

async function loadAlertRecords() {
  recordLoading.value = true
  try {
    const params = { status: statusFilter.value || undefined, level: levelFilter.value || undefined }
    const res = await api.get('/api/alerts', { params })
    alertRecords.value = res.data || []
  } finally {
    recordLoading.value = false
  }
}

async function loadAlertRules() {
  ruleLoading.value = true
  try {
    const res = await api.get('/api/alerts/rules')
    alertRules.value = (res.data || []).map(r => ({ ...r, _toggling: false }))
  } finally {
    ruleLoading.value = false
  }
}

async function handleAcknowledge(record) {
  try {
    await api.put(`/api/alerts/${record.id}/acknowledge`)
    ElMessage.success('告警已确认')
    await loadAlertRecords()
  } catch (e) {
    ElMessage.error('确认失败: ' + e.message)
  }
}

async function handleCreateRule() {
  savingRule.value = true
  try {
    await api.post('/api/alerts/rules', ruleForm.value)
    ElMessage.success('告警规则创建成功')
    showRuleDialog.value = false
    ruleForm.value = { ruleName: '', metricKey: '', comparator: 'GREATER_THAN', threshold: 85, durationSeconds: 120, level: 'WARNING', notifyChannels: ['EMAIL'] }
    await loadAlertRules()
  } finally {
    savingRule.value = false
  }
}

async function toggleRule(rule) {
  rule._toggling = true
  try {
    await api.put(`/api/alerts/rules/${rule.id}`, { enabled: rule.enabled ? 1 : 0 })
    ElMessage.success(rule.enabled ? '规则已启用' : '规则已禁用')
  } catch {
    rule.enabled = !rule.enabled
  } finally {
    rule._toggling = false
  }
}

async function handleDeleteRule(rule) {
  await ElMessageBox.confirm(`确定删除告警规则「${rule.ruleName}」？`, '确认')
  await api.delete(`/api/alerts/rules/${rule.id}`)
  ElMessage.success('规则已删除')
  await loadAlertRules()
}

function statusTagType(status) {
  return status === 'FIRING' ? 'danger' : status === 'ACKNOWLEDGED' ? 'warning' : status === 'RESOLVED' ? 'success' : 'info'
}
function statusLabel(status) {
  return status === 'FIRING' ? '告警中' : status === 'ACKNOWLEDGED' ? '已确认' : status === 'RESOLVED' ? '已恢复' : status
}
function comparatorLabel(c) {
  const map = { GREATER_THAN: '>', LESS_THAN: '<', EQUAL: '=', GREATER_EQUAL: '>=', LESS_EQUAL: '<=' }
  return map[c] || c
}
</script>

<style scoped>
.alert-management {
  padding: 4px;
  color: #e0e0e0;
}
.trigger-value {
  color: #f46649;
  font-weight: bold;
}
.threshold-value {
  font-weight: bold;
  color: #f46649;
  margin-left: 4px;
}
</style>
