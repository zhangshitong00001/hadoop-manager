<template>
  <div>
    <div class="flex items-center justify-between mb-4">
      <h2 class="text-lg font-bold" style="margin:0;color:#303133">审计日志</h2>
    </div>
    <el-card shadow="light">
      <el-table :data="logs" stripe size="small" v-loading="loading" style="width:100%">
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="username" label="用户" width="120" />
        <el-table-column prop="operation" label="操作" width="160" />
        <el-table-column prop="targetType" label="对象类型" width="120" />
        <el-table-column prop="targetId" label="对象ID" width="80" />
        <el-table-column prop="detail" label="详情" min-width="200" />
        <el-table-column prop="status" label="状态" width="80">
          <template #default="{row}">
            <el-tag :type="row.status==='SUCCESS'?'success':'danger'" size="small">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="时间" width="170" />
      </el-table>
    </el-card>
  </div>
</template>
<script setup>
import { ref, onMounted } from 'vue'
import api from '../api'
const logs = ref([])
const loading = ref(false)
onMounted(loadData)
async function loadData() {
  loading.value = true
  try {
    const r = await api.get('/api/operation-logs')
    logs.value = r.data || []
  } catch(e) { console.error(e) }
  finally { loading.value = false }
}
</script>
