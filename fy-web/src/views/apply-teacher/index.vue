<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { applyTeacher, getApplyStatus } from '../../api/user'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const loading = ref(true)
const submitting = ref(false)
const apply = ref(null)

const form = ref({
  name: '',
  title: '',
  yearsExp: null,
  certificate: '',
  specialties: '',
  intro: '',
})

async function load() {
  loading.value = true
  try {
    apply.value = await getApplyStatus()
  } catch (e) {
    apply.value = null
  } finally {
    loading.value = false
  }
}

async function handleSubmit() {
  if (!form.value.name.trim()) {
    ElMessage.warning('请填写讲师姓名')
    return
  }
  if (form.value.intro.trim().length < 10) {
    ElMessage.warning('讲师简介至少 10 个字')
    return
  }

  submitting.value = true
  try {
    const specialties = form.value.specialties
      .split(/[,，、\s]+/)
      .map(item => item.trim())
      .filter(Boolean)

    await applyTeacher({
      name: form.value.name.trim(),
      title: form.value.title.trim(),
      yearsExp: form.value.yearsExp,
      certificate: form.value.certificate.trim(),
      intro: form.value.intro.trim(),
      // 后端 specialties 字段存 JSON 字符串
      specialties: JSON.stringify(specialties),
    })
    ElMessage.success('申请已提交，请等待运营审核')
    await load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

function statusInfo(status) {
  if (status === 0) return { text: '待审核', type: 'warning' }
  if (status === 1) return { text: '审核通过', type: 'success' }
  return { text: '已拒绝', type: 'danger' }
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : ''
}

function parseSpecialties(value) {
  try {
    const list = JSON.parse(value || '[]')
    return Array.isArray(list) ? list : []
  } catch (e) {
    return []
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="apply-page">
    <div class="page-header">
      <h2 class="title">讲师入驻申请</h2>
      <span class="sub">通过审核后即可开设课程、批改作业、查看学员数据</span>
    </div>

    <!-- 已有申请记录 -->
    <el-card v-if="apply" shadow="never">
      <div class="status-head">
        <el-tag :type="statusInfo(apply.auditStatus).type" size="large">
          {{ statusInfo(apply.auditStatus).text }}
        </el-tag>
        <span class="apply-time">提交时间：{{ formatTime(apply.createTime) }}</span>
      </div>

      <el-descriptions :column="2" border class="apply-desc">
        <el-descriptions-item label="讲师姓名">{{ apply.name }}</el-descriptions-item>
        <el-descriptions-item label="讲师头衔">{{ apply.title || '-' }}</el-descriptions-item>
        <el-descriptions-item label="从业年限">
          {{ apply.yearsExp ? apply.yearsExp + ' 年' : '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="资质证明">{{ apply.certificate || '-' }}</el-descriptions-item>
        <el-descriptions-item label="擅长领域" :span="2">
          <el-tag
            v-for="item in parseSpecialties(apply.specialties)"
            :key="item"
            size="small"
            class="specialty-tag"
          >
            {{ item }}
          </el-tag>
          <span v-if="parseSpecialties(apply.specialties).length === 0">-</span>
        </el-descriptions-item>
        <el-descriptions-item label="讲师简介" :span="2">
          {{ apply.intro || '-' }}
        </el-descriptions-item>
      </el-descriptions>

      <el-alert
        v-if="apply.auditStatus === 0"
        title="申请已提交，运营审核通过后会自动将账号升级为讲师"
        type="info"
        :closable="false"
        class="apply-alert"
      />
      <el-alert
        v-else-if="apply.auditStatus === 1"
        title="审核已通过，现在可以在讲师中心开设课程"
        type="success"
        :closable="false"
        class="apply-alert"
      />
      <el-alert
        v-else
        :title="`申请被拒绝：${apply.rejectReason || '未填写原因'}`"
        type="error"
        :closable="false"
        class="apply-alert"
      />
    </el-card>

    <!-- 申请表单 -->
    <el-card v-else shadow="never">
      <el-form label-width="100px" class="apply-form">
        <el-form-item label="讲师姓名" required>
          <el-input v-model="form.name" maxlength="30" placeholder="用于课程页展示" />
        </el-form-item>
        <el-form-item label="讲师头衔">
          <el-input v-model="form.title" maxlength="50" placeholder="例如：Redis 高级工程师" />
        </el-form-item>
        <el-form-item label="从业年限">
          <el-input-number v-model="form.yearsExp" :min="0" :max="50" />
        </el-form-item>
        <el-form-item label="擅长领域">
          <el-input v-model="form.specialties" placeholder="多个领域用逗号分隔，如：Redis,微服务,缓存" />
        </el-form-item>
        <el-form-item label="资质证明">
          <el-input v-model="form.certificate" maxlength="100" placeholder="证书名称或资质说明，可不填" />
        </el-form-item>
        <el-form-item label="讲师简介" required>
          <el-input
            v-model="form.intro"
            type="textarea"
            :rows="5"
            maxlength="500"
            show-word-limit
            placeholder="介绍你的从业经历、擅长方向、教学经验等（至少 10 个字）"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="handleSubmit">
            提交申请
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.apply-page {
  max-width: 820px;
}

.page-header {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 20px;
}

.title {
  margin: 0;
  font-size: 20px;
}

.sub {
  font-size: 13px;
  color: #909399;
}

.status-head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}

.apply-time {
  font-size: 12px;
  color: #909399;
}

.apply-desc {
  margin-bottom: 16px;
}

.specialty-tag {
  margin-right: 6px;
}

.apply-alert {
  margin-top: 8px;
}

.apply-form {
  max-width: 640px;
}
</style>
