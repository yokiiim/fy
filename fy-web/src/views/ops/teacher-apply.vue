<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getTeacherApplies, approveApply, rejectApply } from '../../api/ops'

const loading = ref(true)
const applies = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const auditStatus = ref(0)

const statusText = { 0: '待审核', 1: '已通过', 2: '已拒绝' }
const statusTag = { 0: 'warning', 1: 'success', 2: 'danger' }

async function load() {
  loading.value = true
  try {
    const params = { pageNum: page.value, pageSize }
    // -1 表示全部，此时不传审核状态条件
    if (auditStatus.value >= 0) params.auditStatus = auditStatus.value
    const result = await getTeacherApplies(params)
    applies.value = result.records || []
    total.value = result.total || 0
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

async function handleApprove(row) {
  try {
    await ElMessageBox.confirm(
      `确认通过「${row.name || '该讲师'}」的入驻申请？通过后账号将升级为讲师。`,
      '审核确认',
      { confirmButtonText: '通过', cancelButtonText: '取消', type: 'success' }
    )
  } catch {
    return
  }
  try {
    await approveApply(row.id)
    ElMessage.success('已通过审核，该账号已升级为讲师')
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

async function handleReject(row) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('请填写拒绝原因', '拒绝申请', {
      confirmButtonText: '确认拒绝',
      cancelButtonText: '取消',
      inputPlaceholder: '例如：资质材料不足',
      inputValidator: value => (value && value.trim() ? true : '拒绝原因不能为空'),
    })
    reason = result.value.trim()
  } catch {
    return
  }
  try {
    await rejectApply(row.id, reason)
    ElMessage.success('已拒绝该申请')
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

function parseSpecialties(value) {
  try {
    const list = JSON.parse(value || '[]')
    return Array.isArray(list) ? list : []
  } catch (e) {
    return []
  }
}

function handlePage(value) {
  page.value = value
  load()
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : ''
}

onMounted(load)
</script>

<template>
  <div class="ops-page">
    <div class="page-header">
      <div>
        <h2 class="title">讲师入驻审核</h2>
        <span class="sub">审核学员提交的讲师申请，通过后自动升级为讲师角色</span>
      </div>
    </div>

    <el-card shadow="never">
      <el-radio-group v-model="auditStatus" class="filter" @change="handleFilter">
        <el-radio-button :value="0">待审核</el-radio-button>
        <el-radio-button :value="1">已通过</el-radio-button>
        <el-radio-button :value="2">已拒绝</el-radio-button>
        <el-radio-button :value="-1">全部</el-radio-button>
      </el-radio-group>

      <el-table v-loading="loading" :data="applies" border>
        <el-table-column prop="name" label="讲师姓名" width="120" />
        <el-table-column prop="userId" label="用户ID" width="90" />
        <el-table-column prop="title" label="头衔" width="160" show-overflow-tooltip />
        <el-table-column label="从业年限" width="100">
          <template #default="{ row }">{{ row.yearsExp ? row.yearsExp + ' 年' : '-' }}</template>
        </el-table-column>
        <el-table-column label="擅长领域" min-width="160">
          <template #default="{ row }">
            <el-tag
              v-for="item in parseSpecialties(row.specialties)"
              :key="item"
              size="small"
              class="specialty-tag"
            >
              {{ item }}
            </el-tag>
            <span v-if="parseSpecialties(row.specialties).length === 0">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="intro" label="讲师简介" min-width="220" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTag[row.auditStatus]" size="small">
              {{ statusText[row.auditStatus] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140">
          <template #default="{ row }">
            <template v-if="row.auditStatus === 0">
              <el-button link type="success" @click="handleApprove(row)">通过</el-button>
              <el-button link type="danger" @click="handleReject(row)">拒绝</el-button>
            </template>
            <span v-else-if="row.auditStatus === 2" class="reject-reason">
              {{ row.rejectReason || '-' }}
            </span>
            <span v-else>-</span>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && applies.length === 0" description="暂无申请记录" />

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

.filter {
  margin-bottom: 16px;
}

.specialty-tag {
  margin-right: 6px;
}

.reject-reason {
  font-size: 12px;
  color: #f56c6c;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
