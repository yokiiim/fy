<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getMyCertificates, getCertificateDetail } from '../../api/certificate'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const loading = ref(true)
const certificates = ref([])
const dialogVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

async function load() {
  loading.value = true
  try {
    certificates.value = (await getMyCertificates()) || []
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

async function openDetail(cert) {
  dialogVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getCertificateDetail(cert.id)
  } catch (e) {
    ElMessage.warning('证书详情加载失败')
  } finally {
    detailLoading.value = false
  }
}

function formatTime(time) {
  return time ? String(time).replace('T', ' ').slice(0, 19) : ''
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="cert-page">
    <div class="page-header">
      <h2 class="title">我的证书</h2>
      <span class="sub">通过课程结业考试后即可领取</span>
    </div>

    <el-empty v-if="!loading && certificates.length === 0" description="还没有证书，先完成课程结业考试吧" />

    <el-row :gutter="16">
      <el-col v-for="cert in certificates" :key="cert.id" :xs="24" :sm="12" :md="8">
        <el-card shadow="hover" class="cert-card" @click="openDetail(cert)">
          <div class="cert-icon">证</div>
          <div class="cert-info">
            <div class="cert-no">证书编号</div>
            <div class="cert-no-value">{{ cert.certNo }}</div>
            <div class="cert-meta">
              <span>得分 {{ cert.score }} 分</span>
              <span>{{ formatTime(cert.issueTime) }}</span>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-dialog v-model="dialogVisible" title="结业证书" width="640px">
      <div v-loading="detailLoading" class="cert-wrap">
        <div v-if="detail" class="cert-paper">
          <div class="paper-title">{{ detail.certName || '结业证书' }}</div>
          <div class="paper-name">{{ detail.userName || '学员' }}</div>
          <p class="paper-desc">
            {{ detail.certDesc || `已完成《${detail.courseName}》课程学习，并通过结业考试，特发此证。` }}
          </p>
          <p class="paper-course">课程：{{ detail.courseName }}</p>
          <div class="paper-footer">
            <span>结业成绩：{{ detail.score }} 分</span>
            <span>颁发日期：{{ formatTime(detail.issueTime).slice(0, 10) }}</span>
          </div>
          <div class="paper-no">证书编号：{{ detail.certNo }}</div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.cert-page {
  max-width: 1000px;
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

.cert-card {
  margin-bottom: 16px;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 14px;
}

.cert-card :deep(.el-card__body) {
  display: flex;
  align-items: center;
  gap: 14px;
  width: 100%;
}

.cert-icon {
  width: 48px;
  height: 48px;
  flex-shrink: 0;
  border-radius: 50%;
  background: linear-gradient(135deg, #f6c96b, #e6a23c);
  color: #fff;
  font-size: 20px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}

.cert-info {
  min-width: 0;
}

.cert-no {
  font-size: 12px;
  color: #909399;
}

.cert-no-value {
  font-size: 13px;
  color: #303133;
  word-break: break-all;
  margin: 2px 0 6px;
}

.cert-meta {
  display: flex;
  gap: 12px;
  font-size: 12px;
  color: #909399;
}

.cert-wrap {
  min-height: 200px;
}

/* 证书样式 */
.cert-paper {
  border: 8px double #d4a24c;
  border-radius: 6px;
  padding: 32px 28px 20px;
  text-align: center;
  background: #fffdf7;
}

.paper-title {
  font-size: 26px;
  font-weight: 600;
  letter-spacing: 8px;
  color: #b8860b;
}

.paper-name {
  margin: 20px 0 12px;
  font-size: 22px;
  font-weight: 600;
  color: #303133;
}

.paper-desc {
  color: #606266;
  line-height: 1.9;
  margin: 0 0 8px;
}

.paper-course {
  color: #303133;
  font-weight: 500;
  margin: 0 0 24px;
}

.paper-footer {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: #606266;
  border-top: 1px dashed #e4d5b7;
  padding-top: 12px;
}

.paper-no {
  margin-top: 8px;
  font-size: 12px;
  color: #909399;
  text-align: left;
}
</style>
