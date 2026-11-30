<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getAvailableCoupons, getMyCoupons, receiveCoupon } from '../../api/promotion'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const loading = ref(false)
const available = ref([])
const mine = ref([])
const activeTab = ref('available')
const receivingId = ref(null)

const receivedIds = computed(() => new Set(mine.value.map((c) => c.couponId)))

const statusText = { 0: '未使用', 1: '已使用', 2: '已过期' }
const statusTag = { 0: 'success', 1: 'info', 2: 'info' }

function valueText(coupon) {
  if (coupon.type === 2) return `${(coupon.amount / 10).toFixed(1)}折`
  return `¥${((coupon.amount || 0) / 100).toFixed(0)}`
}

function thresholdText(threshold) {
  return threshold ? `满 ¥${(threshold / 100).toFixed(0)} 可用` : '无门槛'
}

function periodText(start, end) {
  const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 10) : '')
  if (!start && !end) return ''
  return `${fmt(start)} ~ ${fmt(end)}`
}

async function load() {
  loading.value = true
  try {
    const [availableList, myList] = await Promise.all([
      getAvailableCoupons(),
      getMyCoupons(),
    ])
    available.value = availableList || []
    mine.value = myList || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

async function handleReceive(coupon) {
  receivingId.value = coupon.id
  try {
    await receiveCoupon(coupon.id)
    ElMessage.success('领取成功')
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    receivingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="page">
    <h2>优惠中心</h2>

    <el-tabs v-model="activeTab">
      <el-tab-pane label="可领取" name="available">
        <el-empty v-if="!loading && available.length === 0" description="暂无可领取的优惠券" />

        <el-row :gutter="16">
          <el-col v-for="coupon in available" :key="coupon.id" :xs="24" :sm="12" :md="8">
            <el-card shadow="hover" class="coupon">
              <div class="coupon-main">
                <div class="amount">{{ valueText(coupon) }}</div>
                <div class="threshold">{{ thresholdText(coupon.threshold) }}</div>
              </div>
              <div class="coupon-side">
                <div class="name">{{ coupon.name }}</div>
                <div class="period">{{ periodText(coupon.validStart, coupon.validEnd) }}</div>
                <el-button
                  type="primary"
                  size="small"
                  :disabled="receivedIds.has(coupon.id)"
                  :loading="receivingId === coupon.id"
                  @click="handleReceive(coupon)"
                >
                  {{ receivedIds.has(coupon.id) ? '已领取' : '立即领取' }}
                </el-button>
              </div>
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>

      <el-tab-pane :label="`我的优惠券（${mine.length}）`" name="mine">
        <el-empty v-if="!loading && mine.length === 0" description="还没有优惠券，去领一张吧" />

        <el-card v-for="coupon in mine" :key="coupon.userCouponId" shadow="never" class="mine-row">
          <div class="mine-amount">{{ valueText(coupon) }}</div>
          <div class="mine-info">
            <div class="name">{{ coupon.name }}</div>
            <div class="period">
              {{ thresholdText(coupon.threshold) }}
              <span v-if="coupon.validEnd">· {{ String(coupon.validEnd).slice(0, 10) }} 到期</span>
            </div>
          </div>
          <el-tag :type="statusTag[coupon.status] || 'info'" size="small">
            {{ statusText[coupon.status] || '未知' }}
          </el-tag>
        </el-card>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
.page {
  max-width: 1080px;
}

.coupon {
  margin-bottom: 16px;
}

.coupon :deep(.el-card__body) {
  display: flex;
  gap: 16px;
  padding: 16px;
}

.coupon-main {
  width: 96px;
  flex-shrink: 0;
  border-right: 1px dashed #e4e7ed;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
}

.amount {
  color: #f56c6c;
  font-size: 24px;
  font-weight: 700;
}

.threshold {
  font-size: 12px;
  color: #909399;
}

.coupon-side {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: flex-start;
}

.name {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.period {
  font-size: 12px;
  color: #909399;
}

.mine-row {
  margin-bottom: 12px;
}

.mine-row :deep(.el-card__body) {
  display: flex;
  align-items: center;
  gap: 16px;
}

.mine-amount {
  width: 88px;
  color: #f56c6c;
  font-size: 20px;
  font-weight: 700;
  text-align: center;
}

.mine-info {
  flex: 1;
  min-width: 0;
}
</style>
