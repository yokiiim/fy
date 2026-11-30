<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getOpsUsers, updateOpsUserStatus } from '../../api/ops'

const loading = ref(true)
const users = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const role = ref(-1)
const statusChangingId = ref(null)

const roleOptions = [
  { value: -1, label: '全部角色' },
  { value: 2, label: '学员' },
  { value: 3, label: '讲师' },
  { value: 4, label: '客户' },
  { value: 1, label: '运营' },
  { value: 0, label: '超级管理员' },
]

const roleText = {
  0: '超级管理员',
  1: '运营',
  2: '学员',
  3: '讲师',
  4: '客户',
}

const roleTag = {
  0: 'danger',
  1: 'warning',
  2: 'success',
  3: '',
  4: 'info',
}

async function load() {
  loading.value = true
  try {
    const params = { pageNum: page.value, pageSize }
    // -1 表示全部角色，不传角色条件
    if (role.value >= 0) params.role = role.value
    const result = await getOpsUsers(params)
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
    await updateOpsUserStatus(user.id, nextStatus)
    user.status = nextStatus
    ElMessage.success(`已${actionText}`)
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    statusChangingId.value = null
  }
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : '-'
}

function handlePage(value) {
  page.value = value
  load()
}

onMounted(load)
</script>

<template>
  <div class="ops-page">
    <div class="page-header">
      <div>
        <h2 class="title">用户管理</h2>
        <span class="sub">按角色筛选用户，并管理账号的启用与禁用状态</span>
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
        <el-table-column label="昵称" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.nickname || row.username || '-' }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="140" />
        <el-table-column label="角色" width="130">
          <template #default="{ row }">
            <el-tag :type="roleTag[row.role] || 'info'" size="small">
              {{ roleText[row.role] || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ row.status === 1 ? '正常' : '已禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              size="small"
              :type="row.status === 1 ? 'danger' : 'success'"
              :loading="statusChangingId === row.id"
              @click="changeStatus(row, row.status === 1 ? 0 : 1)"
            >
              {{ row.status === 1 ? '禁用' : '启用' }}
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
  </div>
</template>

<style scoped>
.ops-page {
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
</style>
