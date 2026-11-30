<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getAdminUsers,
  updateAdminUserStatus,
  updateUserRole,
  resetUserPassword,
} from '../../api/admin'

const loading = ref(true)
const users = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const role = ref(-1)
const statusChangingId = ref(null)
const roleChangingId = ref(null)
const pwdChangingId = ref(null)

// 角色筛选与展示
const roleOptions = [
  { value: -1, label: '全部角色' },
  { value: 0, label: '超级管理员' },
  { value: 1, label: '运营' },
  { value: 2, label: '学员' },
  { value: 3, label: '讲师' },
  { value: 4, label: '客户' },
]

const roleText = { 0: '超级管理员', 1: '运营', 2: '学员', 3: '讲师', 4: '客户' }
const roleTag = { 0: 'danger', 1: 'warning', 2: 'success', 3: '', 4: 'info' }

// 任命角色弹窗
const roleDialog = ref(false)
const currentUser = ref(null)
const newRole = ref(2)
const roleAssignOptions = [
  { value: 0, label: '超级管理员' },
  { value: 1, label: '运营' },
  { value: 2, label: '学员' },
  { value: 3, label: '讲师' },
  { value: 4, label: '客户' },
]

async function load() {
  loading.value = true
  try {
    const params = { pageNum: page.value, pageSize }
    if (role.value >= 0) params.role = role.value
    const result = await getAdminUsers(params)
    users.value = result?.records || []
    total.value = result?.total || 0
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function handleFilter() {
  page.value = 1
  load()
}

function handleReset() {
  role.value = -1
  handleFilter()
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : '-'
}

function handlePage(value) {
  page.value = value
  load()
}

// 启用/禁用
async function changeStatus(user, nextStatus) {
  const actionText = nextStatus === 0 ? '禁用' : '启用'
  const displayName = user.nickname || user.username || `ID ${user.id}`
  try {
    await ElMessageBox.confirm(
      `确认${actionText}用户“${displayName}”吗？${nextStatus === 0 ? '禁用后该账号将无法登录。' : ''}`,
      `${actionText}用户`,
      { confirmButtonText: '确认', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  statusChangingId.value = user.id
  try {
    await updateAdminUserStatus(user.id, nextStatus)
    user.status = nextStatus
    ElMessage.success(`已${actionText}`)
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    statusChangingId.value = null
  }
}

// 打开任命角色弹窗
function openRoleDialog(user) {
  currentUser.value = user
  newRole.value = user.role
  roleDialog.value = true
}

async function confirmRole() {
  if (!currentUser.value) return
  if (newRole.value === currentUser.value.role) {
    ElMessage.info('角色未变化')
    roleDialog.value = false
    return
  }
  roleChangingId.value = currentUser.value.id
  try {
    await updateUserRole(currentUser.value.id, newRole.value)
    currentUser.value.role = newRole.value
    ElMessage.success(`已将角色改为「${roleText[newRole.value]}」`)
    roleDialog.value = false
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    roleChangingId.value = null
  }
}

// 重置密码
async function handleResetPwd(user) {
  const displayName = user.nickname || user.username || `ID ${user.id}`
  try {
    await ElMessageBox.confirm(
      `确认将用户“${displayName}”的密码重置为默认密码 123456 吗？`,
      '重置密码',
      { confirmButtonText: '确认重置', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  pwdChangingId.value = user.id
  try {
    const newPwd = await resetUserPassword(user.id)
    ElMessage.success(`已重置，新密码为：${newPwd}`)
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    pwdChangingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="admin-page">
    <div class="page-header">
      <div>
        <h2 class="title">用户管理（超管）</h2>
        <span class="sub">查看全平台用户，可启用/禁用账号、任命角色、重置密码</span>
      </div>
    </div>

    <el-card shadow="never">
      <div class="toolbar">
        <el-select v-model="role" class="role-select" @change="handleFilter">
          <el-option
            v-for="item in roleOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-button @click="handleReset">重置</el-button>
      </div>

      <el-table v-loading="loading" :data="users" border>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="昵称" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.nickname || row.username || '-' }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="130" />
        <el-table-column label="角色" width="120">
          <template #default="{ row }">
            <el-tag :type="roleTag[row.role] || 'info'" size="small">
              {{ roleText[row.role] || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ row.status === 1 ? '正常' : '已禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="160">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button
              size="small"
              :type="row.status === 1 ? 'danger' : 'success'"
              :loading="statusChangingId === row.id"
              @click="changeStatus(row, row.status === 1 ? 0 : 1)"
            >
              {{ row.status === 1 ? '禁用' : '启用' }}
            </el-button>
            <el-button size="small" @click="openRoleDialog(row)">任命角色</el-button>
            <el-button
              size="small"
              type="warning"
              :loading="pwdChangingId === row.id"
              @click="handleResetPwd(row)"
            >
              重置密码
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && users.length === 0" description="暂无用户" />

      <div v-if="total > pageSize" class="pager">
        <el-pagination
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="pageSize"
          :current-page="page"
          @current-change="handlePage"
        />
      </div>
    </el-card>

    <!-- 任命角色弹窗 -->
    <el-dialog v-model="roleDialog" title="任命角色" width="400px">
      <p class="dialog-tip">
        当前用户：{{ currentUser?.nickname || currentUser?.username || `ID ${currentUser?.id}` }}
      </p>
      <el-select v-model="newRole" class="role-select" placeholder="请选择角色">
        <el-option
          v-for="item in roleAssignOptions"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <template #footer>
        <el-button @click="roleDialog = false">取消</el-button>
        <el-button type="primary" :loading="!!roleChangingId" @click="confirmRole">确认</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.admin-page {
  max-width: 1100px;
}

.page-header {
  margin-bottom: 20px;
}

.title {
  margin: 0 0 6px;
  font-size: 20px;
}

.sub {
  font-size: 13px;
  color: #909399;
}

.toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}

.role-select {
  width: 160px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.dialog-tip {
  margin: 0 0 12px;
  color: #606266;
  font-size: 13px;
}
</style>
