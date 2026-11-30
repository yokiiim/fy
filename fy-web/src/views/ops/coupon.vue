<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getOpsCoupons,
  createCoupon,
  updateOpsCouponStatus,
} from '../../api/ops'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const statusFilter = ref(null)

const dialogVisible = ref(false)
const submitting = ref(false)
const form = ref({
  name: '',
  type: 1,
  threshold: 0,
  amount: 0,
  totalCount: 100,
  validStart: '',
  validEnd: '',
})

const typeText = { 1: '满减', 2: '折扣' }

async function load() {
  loading.value = true
  try {
    const result = await getOpsCoupons({
      pageNum: page.value,
      pageSize,
      status: statusFilter.value,
    })
    list.value = result.records || []
    total.value = result.total || 0
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function handlePage(value) {
  page.value = value
  load()
}

function handleFilter() {
  page.value = 1
  load()
}

function openCreate() {
  form.value = {
    name: '',
    type: 1,
    threshold: 0,
    amount: 0,
    totalCount: 100,
    validStart: '',
    validEnd: '',
  }
  dialogVisible.value = true
}

async function handleCreate() {
  const f = form.value
  if (!f.name.trim()) {
    ElMessage.warning('请输入券名称')
    return
  }
  if (!f.amount || f.amount <= 0) {
    ElMessage.warning(f.type === 2 ? '请输入折扣值（如 85 表示 8.5 折）' : '请输入满减金额（分）')
    return
  }
  if (!f.validStart || !f.validEnd) {
    ElMessage.warning('请选择有效期')
    return
  }
  submitting.value = true
  try {
    await createCoupon({
      name: f.name.trim(),
      type: f.type,
      threshold: Number(f.threshold) || 0,
      amount: Number(f.amount),
      totalCount: Number(f.totalCount) || 0,
      validStart: f.validStart,
      validEnd: f.validEnd,
    })
    ElMessage.success('优惠券已创建')
    dialogVisible.value = false
    page.value = 1
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  try {
    await updateOpsCouponStatus(row.id, next)
    ElMessage.success(next === 1 ? '已启用' : '已停用')
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <div class="header">
      <h2>优惠券管理</h2>
      <div class="header-actions">
        <el-select
          v-model="statusFilter"
          placeholder="全部状态"
          clearable
          size="small"
          class="filter"
          @change="handleFilter"
        >
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" size="small" @click="openCreate">创建优惠券</el-button>
      </div>
    </div>

    <el-table :data="list" border>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="name" label="名称" min-width="160" />
      <el-table-column label="类型" width="80">
        <template #default="{ row }">{{ typeText[row.type] || '-' }}</template>
      </el-table-column>
      <el-table-column label="门槛" width="110">
        <template #default="{ row }">
          {{ row.threshold ? `满¥${(row.threshold / 100).toFixed(0)}` : '无门槛' }}
        </template>
      </el-table-column>
      <el-table-column label="优惠" width="110">
        <template #default="{ row }">
          {{ row.type === 2 ? `${(row.amount / 10).toFixed(1)}折` : `¥${(row.amount / 100).toFixed(0)}` }}
        </template>
      </el-table-column>
      <el-table-column label="领取/总量" width="110">
        <template #default="{ row }">{{ row.receiveCount || 0 }} / {{ row.totalCount || 0 }}</template>
      </el-table-column>
      <el-table-column label="有效期" min-width="200">
        <template #default="{ row }">
          {{ String(row.validStart || '').slice(0, 10) }} ~ {{ String(row.validEnd || '').slice(0, 10) }}
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="110">
        <template #default="{ row }">
          <el-button
            size="small"
            :type="row.status === 1 ? 'danger' : 'success'"
            link
            @click="toggleStatus(row)"
          >
            {{ row.status === 1 ? '停用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > pageSize"
      class="pager"
      layout="prev, pager, next"
      :total="total"
      :page-size="pageSize"
      :current-page="page"
      @current-change="handlePage"
    />

    <el-dialog v-model="dialogVisible" title="创建优惠券" width="520px">
      <el-form label-width="110px">
        <el-form-item label="券名称">
          <el-input v-model="form.name" maxlength="50" placeholder="例如：满100减20" />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="form.type">
            <el-radio :value="1">满减</el-radio>
            <el-radio :value="2">折扣</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="使用门槛(分)">
          <el-input-number v-model="form.threshold" :min="0" :step="1000" />
        </el-form-item>
        <el-form-item :label="form.type === 2 ? '折扣值(85=8.5折)' : '满减金额(分)'">
          <el-input-number v-model="form.amount" :min="1" :step="form.type === 2 ? 5 : 500" />
        </el-form-item>
        <el-form-item label="发行总量">
          <el-input-number v-model="form.totalCount" :min="1" />
        </el-form-item>
        <el-form-item label="生效时间">
          <el-date-picker
            v-model="form.validStart"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            placeholder="开始时间"
          />
        </el-form-item>
        <el-form-item label="失效时间">
          <el-date-picker
            v-model="form.validEnd"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            placeholder="结束时间"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleCreate">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.header-actions {
  display: flex;
  gap: 12px;
  align-items: center;
}

.filter {
  width: 120px;
}

.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
