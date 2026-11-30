<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getCourseDetail } from '../../api/course'
import { getMyCoupons } from '../../api/promotion'
import { createOrder, payOrder } from '../../api/trade'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const courseId = Number(route.params.courseId)

const loading = ref(false)
const submitting = ref(false)
const course = ref({})
const order = ref(null)

const isFree = computed(() => course.value.isFree === 1 || course.value.price === 0)

// 可用优惠券（未使用且达到门槛）
const coupons = ref([])
const selectedUserCouponId = ref(null)

const discountAmount = computed(() => {
  const coupon = coupons.value.find((c) => c.userCouponId === selectedUserCouponId.value)
  if (!coupon) return 0
  const price = course.value.price || 0
  if (coupon.type === 2) {
    return Math.max(0, price - Math.floor((price * coupon.amount) / 100))
  }
  return Math.min(coupon.amount || 0, price)
})

const payableAmount = computed(() => Math.max(0, (course.value.price || 0) - discountAmount.value))

function couponLabel(coupon) {
  const value = coupon.type === 2 ? `${(coupon.amount / 10).toFixed(1)}折` : `减¥${(coupon.amount / 100).toFixed(0)}`
  return `${coupon.name}（${value}）`
}

async function load() {
  loading.value = true
  try {
    const detail = await getCourseDetail(courseId)
    course.value = detail?.course || {}
    if (!isFree.value) {
      const myCoupons = await getMyCoupons()
      coupons.value = (myCoupons || []).filter(
        (c) => c.status === 0 && (course.value.price || 0) >= (c.threshold || 0)
      )
    }
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

// 创建订单
async function handleCreate() {
  submitting.value = true
  try {
    const params = {
      courseId,
    }
    if (selectedUserCouponId.value) {
      params.userCouponId = selectedUserCouponId.value
    }
    order.value = await createOrder(params)
    ElMessage.success('订单已创建，请完成支付')
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

// 模拟支付
async function handlePay() {
  try {
    await ElMessageBox.confirm(
      `确认支付 ¥${(order.value.realAmount / 100).toFixed(2)} 吗？`,
      '模拟支付',
      { confirmButtonText: '确认支付', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  submitting.value = true
  try {
    await payOrder(order.value.id)
    ElMessage.success('支付成功，课表已生成')
    router.replace('/learning')
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

// 分转元
function yuan(fen) {
  return `¥${((fen || 0) / 100).toFixed(2)}`
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="page">
    <el-card shadow="never" header="确认订单">
      <div class="course">
        <div class="cover">
          <el-image v-if="course.cover" :src="course.cover" fit="cover" class="cover-img" />
          <span v-else class="cover-text">{{ course.name?.slice(0, 1) || '课' }}</span>
        </div>
        <div class="info">
          <div class="name">{{ course.name }}</div>
          <div class="price">{{ isFree ? '免费' : yuan(course.price) }}</div>
        </div>
      </div>

      <div v-if="!order && !isFree && coupons.length" class="coupon-row">
        <span class="coupon-label">优惠券</span>
        <el-select
          v-model="selectedUserCouponId"
          class="coupon-select"
          placeholder="不使用优惠券"
          clearable
        >
          <el-option
            v-for="c in coupons"
            :key="c.userCouponId"
            :label="couponLabel(c)"
            :value="c.userCouponId"
          />
        </el-select>
        <span v-if="discountAmount > 0" class="discount">
          已抵扣 {{ yuan(discountAmount) }}，应付 <b>{{ yuan(payableAmount) }}</b>
        </span>
      </div>

      <el-descriptions v-if="order" :column="1" border class="order-info">
        <el-descriptions-item label="订单号">{{ order.id }}</el-descriptions-item>
        <el-descriptions-item label="订单金额">{{ yuan(order.totalAmount) }}</el-descriptions-item>
        <el-descriptions-item label="优惠金额">{{ yuan(order.discountAmount) }}</el-descriptions-item>
        <el-descriptions-item label="应付金额">
          <span class="pay-amount">{{ yuan(order.realAmount) }}</span>
        </el-descriptions-item>
      </el-descriptions>

      <div class="actions">
        <template v-if="!order">
          <el-button type="primary" :loading="submitting" @click="handleCreate">
            提交订单
          </el-button>
        </template>
        <template v-else>
          <el-button type="success" :loading="submitting" @click="handlePay">
            模拟支付 {{ yuan(order.realAmount) }}
          </el-button>
        </template>
        <el-button @click="router.back()">返回</el-button>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.page {
  max-width: 720px;
}

.course {
  display: flex;
  gap: 16px;
  margin-bottom: 20px;
}

.cover {
  width: 160px;
  height: 90px;
  border-radius: 4px;
  overflow: hidden;
  background: #f0f2f5;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.cover-img {
  width: 100%;
  height: 100%;
}

.cover-text {
  font-size: 32px;
  color: #c0c4cc;
}

.info {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 8px;
}

.name {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.price {
  color: #f56c6c;
  font-size: 18px;
  font-weight: 600;
}

.order-info {
  margin-bottom: 20px;
}

.coupon-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
}

.coupon-label {
  color: #606266;
  font-size: 14px;
}

.coupon-select {
  width: 280px;
}

.discount {
  font-size: 13px;
  color: #f56c6c;
}

.pay-amount {
  color: #f56c6c;
  font-weight: 600;
  font-size: 16px;
}

.actions {
  display: flex;
  gap: 12px;
}
</style>
