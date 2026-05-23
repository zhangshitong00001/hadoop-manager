<template>
  <div>
    <div class="flex items-center justify-between mb-4">
      <h2 class="text-lg font-bold" style="margin:0;color:#303133">Hive 元数据</h2>
      <el-button size="small" @click="loadDatabases" :loading="loading" type="primary">刷新</el-button>
    </div>

    <el-row :gutter="16">
      <!-- 左侧：数据库列表 -->
      <el-col :span="6">
        <el-card shadow="light">
          <template #header><span style="font-weight:600">数据库</span></template>
          <div v-for="db in databases" :key="db.name"
            @click="selectDatabase(db.name)"
            :style="{padding:'8px 12px',cursor:'pointer',borderRadius:'4px',marginBottom:'4px',
              background:selectedDb===db.name?'#ecf5ff':'transparent',color:selectedDb===db.name?'#409eff':'#606266'}"
            @mouseenter="$event.target.style.background=selectedDb===db.name?'#ecf5ff':'#f5f7fa'"
            @mouseleave="$event.target.style.background=selectedDb===db.name?'#ecf5ff':'transparent'">
            📁 {{ db.name }}
          </div>
          <el-empty v-if="!databases.length" description="暂无数据库" :image-size="50" />
        </el-card>
      </el-col>

      <!-- 中间：表列表 -->
      <el-col :span="8">
        <el-card shadow="light">
          <template #header>
            <div class="flex items-center justify-between">
              <span style="font-weight:600">{{ selectedDb || '选择数据库' }} 的表</span>
              <span v-if="tables.length" style="color:#909399;font-size:12px">{{ tables.length }} 张</span>
            </div>
          </template>
          <div v-for="t in tables" :key="t.name"
            @click="selectTable(t.name)"
            :style="{padding:'8px 12px',cursor:'pointer',borderRadius:'4px',marginBottom:'4px',
              background:selectedTable===t.name?'#ecf5ff':'transparent',color:selectedTable===t.name?'#409eff':'#606266'}"
            @mouseenter="$event.target.style.background=selectedTable===t.name?'#ecf5ff':'#f5f7fa'"
            @mouseleave="$event.target.style.background=selectedTable===t.name?'#ecf5ff':'transparent'">
            📋 {{ t.name }}
          </div>
          <el-empty v-if="!selectedDb" description="请先选择数据库" :image-size="50" />
          <el-empty v-else-if="!tables.length" description="暂无表" :image-size="50" />
        </el-card>
      </el-col>

      <!-- 右侧：字段 + 权限 -->
      <el-col :span="10">
        <el-card shadow="light" class="mb-3">
          <template #header>
            <div class="flex items-center justify-between">
              <span style="font-weight:600">{{ selectedTable ? selectedDb+'.'+selectedTable : '选择表' }}</span>
              <div class="flex items-center gap-2" v-if="columns.length">
                <el-button size="small" @click="previewData">预览数据</el-button>
                <el-button size="small" type="primary" @click="showGrant=true">分配权限</el-button>
              </div>
            </div>
          </template>
          <el-table v-if="columns.length" :data="columns" size="small" stripe>
            <el-table-column prop="name" label="字段名" width="150" />
            <el-table-column prop="type" label="类型" width="120" />
            <el-table-column prop="comment" label="注释" />
          </el-table>
          <el-empty v-else-if="!selectedTable" description="请先选择表" :image-size="50" />
          <el-empty v-else description="加载中..." :image-size="50" />
        </el-card>

        <!-- 数据预览 -->
        <el-card shadow="light" v-if="previewRows.length">
          <template #header><span style="font-weight:600">数据预览 (前 {{ previewRows.length }} 行)</span></template>
          <el-table :data="previewRows" size="small" stripe border style="width:100%">
            <el-table-column v-for="col in previewCols" :key="col" :prop="col" :label="col" min-width="100">
              <template #default="{row}">{{ row[col] ?? '-' }}</template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <!-- 分配权限对话框 -->
    <el-dialog v-model="showGrant" title="分配表权限" width="650px">
      <div class="mb-3">
        <span style="font-weight:600">{{ selectedDb }}.{{ selectedTable }}</span>
      </div>
      <el-form label-width="100px">
        <el-form-item label="授权对象">
          <el-select v-model="grantUserId" placeholder="选择用户" style="width:100%" filterable>
            <el-option v-for="u in users" :key="u.id" :label="u.username + ' (' + (u.realName||'') + ')'" :value="u.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="权限级别">
          <el-radio-group v-model="grantLevel">
            <el-radio value="READ">只读</el-radio>
            <el-radio value="WRITE">只写</el-radio>
            <el-radio value="READ_WRITE">读写</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="字段权限">
          <div v-for="col in columns" :key="col.name" class="flex items-center gap-2 mb-1">
            <el-checkbox :model-value="grantColumns[col.name]?.checked" @change="e => { if(!grantColumns[col.name]) grantColumns[col.name] = {checked:e,perm:'READ',mask:''}; else grantColumns[col.name].checked = e }">
              <span class="font-mono text-sm">{{ col.name }}</span>
              <span class="text-xs text-gray-400 ml-1">({{ col.type }})</span>
            </el-checkbox>
            <el-select v-if="grantColumns[col.name]?.checked" v-model="grantColumns[col.name].perm" size="small" style="width:80px">
              <el-option label="读" value="READ" />
              <el-option label="写" value="WRITE" />
              <el-option label="读写" value="READ_WRITE" />
            </el-select>
            <el-select v-if="grantColumns[col.name]?.checked" v-model="grantColumns[col.name].mask" size="small" style="width:100px" placeholder="脱敏">
              <el-option label="不脱敏" value="" />
              <el-option label="全部脱敏" value="MASK_FULL" />
              <el-option label="手机号" value="MASK_PHONE" />
              <el-option label="邮箱" value="MASK_EMAIL" />
            </el-select>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showGrant=false">取消</el-button>
        <el-button type="primary" @click="submitGrant" :loading="granting">授权</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, watch } from 'vue'
import { ElMessage } from 'element-plus'
import api from '../api'

const loading = ref(false)
const databases = ref([])
const tables = ref([])
const columns = ref([])
const previewRows = ref([])
const previewCols = ref([])
const selectedDb = ref('')
const selectedTable = ref('')
const users = ref([])
const showGrant = ref(false)
const granting = ref(false)
const grantUserId = ref(null)
const grantLevel = ref('READ')
const grantColumns = reactive({})

onMounted(async () => {
  await loadDatabases()
  try { const r = await api.get('/api/users'); users.value = r.data || [] } catch(e) {}
})

async function loadDatabases() {
  loading.value = true
  try { const r = await api.get('/api/hive/databases'); databases.value = r.data || [] }
  catch(e) { console.error(e) }
  finally { loading.value = false }
}

async function selectDatabase(name) {
  selectedDb.value = name
  selectedTable.value = ''
  columns.value = []
  previewRows.value = []
  try { const r = await api.get(`/api/hive/${name}/tables`); tables.value = r.data || [] }
  catch(e) { console.error(e) }
}

async function selectTable(name) {
  selectedTable.value = name
  columns.value = []
  previewRows.value = []
  try { const r = await api.get(`/api/hive/${selectedDb.value}/tables/${name}/columns`); columns.value = r.data || [] }
  catch(e) { console.error(e) }
}

async function previewData() {
  try {
    const r = await api.get(`/api/hive/${selectedDb.value}/tables/${selectedTable.value}/preview?limit=10`)
    const data = r.data || []
    previewRows.value = data
    previewCols.value = data.length ? Object.keys(data[0]) : []
  } catch(e) { ElMessage.error('预览失败: ' + e.message) }
}

function updateGrantCol(name) {
  if (!grantColumns[name]) {
    grantColumns[name] = reactive({ checked: false, perm: 'READ', mask: '' })
  }
}

async function submitGrant() {
  if (!grantUserId.value) { ElMessage.warning('请选择用户'); return }
  granting.value = true
  try {
    const colConfigs = Object.entries(grantColumns)
      .filter(([_, v]) => v.checked)
      .map(([name, v]) => ({ columnName: name, permType: v.perm, maskType: v.mask || null }))
    await api.post(`/api/users/${grantUserId.value}/table-permissions`, {
      dbName: selectedDb.value,
      tableName: selectedTable.value,
      permission: grantLevel.value,
      columns: colConfigs
    })
    ElMessage.success('权限分配成功')
    showGrant.value = false
  } catch(e) { ElMessage.error('授权失败: ' + e.message) }
  finally { granting.value = false }
}
</script>
