<template>
  <div class="user-management">
    <el-card class="mb-4">
      <template #header>
        <div class="flex justify-between items-center">
          <span class="text-lg font-bold">用户管理</span>
          <div class="flex items-center gap-3">
            <el-input
              v-model="search"
              placeholder="搜索用户名/姓名/邮箱..."
              size="small"
              clearable
              :prefix-icon="Search"
              style="width:240px"
            />
            <el-button type="primary" @click="showCreateDialog = true">
              + 创建用户
            </el-button>
          </div>
        </div>
      </template>

      <el-table :data="filteredUsers" v-loading="loading" stripe style="width: 100%">
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="username" label="用户名" width="140" />
        <el-table-column prop="realName" label="真实姓名" width="120" />
        <el-table-column prop="email" label="邮箱" min-width="180" />
        <el-table-column label="角色" min-width="150">
          <template #default="{ row }">
            <el-tag v-for="role in row.roles" :key="role.id" class="mr-1" size="small"
                    :type="role.roleCode === 'SUPER_ADMIN' ? 'danger' : 'info'">
              {{ role.roleName }}
            </el-tag>
            <el-button link type="primary" size="small"
                       @click="openAssignRole(row)">
              分配角色
            </el-button>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ row.status === 1 ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="danger" size="small"
                       @click="handleDeleteUser(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 创建用户对话框 -->
    <el-dialog v-model="showCreateDialog" title="创建用户" width="500px" @close="resetCreateForm">
      <el-form :model="createForm" :rules="formRules" ref="createFormRef" label-width="100px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="createForm.username" placeholder="登录用户名" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="createForm.password" type="password" show-password />
        </el-form-item>
        <el-form-item label="真实姓名" prop="realName">
          <el-input v-model="createForm.realName" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="createForm.email" placeholder="用于告警通知" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="createForm.phone" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreateDialog = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="handleCreateUser">
          创建
        </el-button>
      </template>
    </el-dialog>

    <!-- 分配角色对话框 -->
    <el-dialog v-model="showRoleDialog" title="分配角色" width="450px">
      <el-checkbox-group v-model="selectedRoleIds">
        <el-checkbox v-for="role in roles" :key="role.id" :label="role.id">
          {{ role.roleName }}
          <span class="text-gray-400 text-sm">({{ role.roleCode }})</span>
        </el-checkbox>
      </el-checkbox-group>
      <template #footer>
        <el-button @click="showRoleDialog = false">取消</el-button>
        <el-button type="primary" :loading="assigning" @click="handleAssignRole">
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import api from '../api'

const users = ref([])
const roles = ref([])
const loading = ref(false)
const creating = ref(false)
const assigning = ref(false)
const search = ref('')

const showCreateDialog = ref(false)
const createFormRef = ref(null)
const createForm = ref({
  username: '',
  password: '',
  realName: '',
  email: '',
  phone: ''
})
const formRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  email: [{ type: 'email', message: '请输入正确的邮箱', trigger: 'blur' }]
}

const showRoleDialog = ref(false)
const selectedUser = ref(null)
const selectedRoleIds = ref([])

const filteredUsers = computed(() => {
  if (!search.value) return users.value
  const q = search.value.toLowerCase()
  return users.value.filter(u =>
    u.username.toLowerCase().includes(q) ||
    u.realName.toLowerCase().includes(q) ||
    (u.email || '').toLowerCase().includes(q)
  )
})

onMounted(async () => {
  await refreshUserList()
  await loadRoles()
})

async function refreshUserList() {
  loading.value = true
  try {
    const res = await api.get('/api/users')
    users.value = res.data
  } finally {
    loading.value = false
  }
}

async function loadRoles() {
  try {
    const res = await api.get('/api/permissions/roles')
    roles.value = res.data
  } catch (e) { console.error('加载角色失败', e) }
}

function resetCreateForm() {
  createForm.value = { username: '', password: '', realName: '', email: '', phone: '' }
}

async function handleCreateUser() {
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return
  creating.value = true
  try {
    await api.post('/api/users', createForm.value)
    ElMessage.success('用户创建成功')
    showCreateDialog.value = false
    await refreshUserList()
  } finally {
    creating.value = false
  }
}

function openAssignRole(user) {
  selectedUser.value = user
  selectedRoleIds.value = (user.roles || []).map(r => r.id)
  showRoleDialog.value = true
}

async function handleAssignRole() {
  assigning.value = true
  try {
    await api.post(`/api/users/${selectedUser.value.id}/roles`, { roleIds: selectedRoleIds.value })
    ElMessage.success('角色分配成功')
    showRoleDialog.value = false
    await refreshUserList()
  } finally {
    assigning.value = false
  }
}

async function handleDeleteUser(user) {
  await ElMessageBox.confirm(`确定删除用户 ${user.username}？`, '警告', {
    confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning'
  })
  await api.delete(`/api/users/${user.id}`)
  ElMessage.success('用户已删除')
  await refreshUserList()
}
</script>

<style scoped>
.user-management {
  padding: 4px;
}
</style>
