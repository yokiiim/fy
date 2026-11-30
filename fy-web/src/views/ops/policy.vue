<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getOpsPolicies,
  createOpsPolicy,
  updateOpsPolicy,
  updateOpsPolicyStatus,
  previewOpsPolicy,
} from '../../api/ops'

const categories = [
  { value: 'REFUND', label: '退款/支付' },
  { value: 'INVOICE', label: '发票' },
  { value: 'EXAM', label: '考试/证书' },
  { value: 'ACCOUNT', label: '账号/安全' },
  { value: 'PROMISE', label: '承诺/赔付' },
  { value: 'PRICE', label: '价格/活动' },
  { value: 'ORDER', label: '订单/售后' },
  { value: 'LEGAL', label: '投诉/合规' },
  { value: 'SCOPE', label: '超范围咨询' },
  { value: 'SYSTEM', label: '系统异常' },
  { value: 'OTHER', label: '其他' },
]

const scopeText = { ALL: '全部', CHAT: 'AI 对话', TICKET: '工单归类' }
const scopeTag = { ALL: 'info', CHAT: 'primary', TICKET: 'warning' }

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const filters = ref({ keyword: '', scope: '', status: null })

const dialogVisible = ref(false)
const submitting = ref(false)
const editingId = ref(null)
const form = ref(emptyForm())

function emptyForm() {
  return {
    code: '',
    category: 'OTHER',
    scope: 'ALL',
    title: '',
    keywords: '',
    excludeKeywords: '',
    priority: 0,
    status: 1,
    answer: '',
  }
}

function categoryText(value) {
  return categories.find(item => item.value === value)?.label || value || '-'
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

async function load() {
  loading.value = true
  try {
    const result = await getOpsPolicies({
      pageNum: page.value,
      pageSize,
      keyword: filters.value.keyword || undefined,
      scope: filters.value.scope || undefined,
      status: filters.value.status === null ? undefined : filters.value.status,
    })
    list.value = result.records || []
    total.value = result.total || 0
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  filters.value = { keyword: '', scope: '', status: null }
  page.value = 1
  load()
}

function handlePage(value) {
  page.value = value
  load()
}

function openCreate() {
  editingId.value = null
  form.value = emptyForm()
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  form.value = {
    code: row.code,
    category: row.category,
    scope: row.scope || 'ALL',
    title: row.title,
    keywords: row.keywords,
    excludeKeywords: row.excludeKeywords || '',
    priority: row.priority ?? 0,
    status: row.status,
    answer: row.answer,
  }
  dialogVisible.value = true
}

async function submit() {
  const f = form.value
  if (!f.code.trim()) {
    ElMessage.warning('请输入规则编号')
    return
  }
  if (!f.title.trim()) {
    ElMessage.warning('请输入规则标题')
    return
  }
  if (!f.keywords.trim()) {
    ElMessage.warning('请输入关键词')
    return
  }
  if (!f.answer.trim()) {
    ElMessage.warning('请输入固定话术')
    return
  }
  const payload = {
    code: f.code.trim(),
    category: f.category,
    scope: f.scope,
    title: f.title.trim(),
    keywords: f.keywords.trim(),
    excludeKeywords: f.excludeKeywords.trim(),
    priority: Number(f.priority) || 0,
    status: f.status,
    answer: f.answer,
  }
  submitting.value = true
  try {
    if (editingId.value) {
      await updateOpsPolicy(editingId.value, payload)
      ElMessage.success('规则已更新')
    } else {
      await createOpsPolicy(payload)
      ElMessage.success('规则已创建')
    }
    dialogVisible.value = false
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
    await updateOpsPolicyStatus(row.id, next)
    ElMessage.success(next === 1 ? '规则已启用' : '规则已停用')
    load()
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  }
}

// ---------------- 命中预览（dry-run，不写命中统计） ----------------

const previewVisible = ref(false)
const previewLoading = ref(false)
const previewQuestion = ref('')
const previewScene = ref('CHAT')
const previewResult = ref(null)
const reasonText = {
  SCOPE_MISMATCH: '生效范围不匹配',
  EXCLUDED: '被排除词跳过',
  LOWER_PRIORITY: '优先级更低',
}

function openPreview() {
  previewQuestion.value = ''
  previewScene.value = 'CHAT'
  previewResult.value = null
  previewVisible.value = true
}

async function runPreview() {
  if (!previewQuestion.value.trim()) {
    ElMessage.warning('请输入要预览的问题')
    return
  }
  previewLoading.value = true
  try {
    previewResult.value = await previewOpsPolicy({
      question: previewQuestion.value.trim(),
      scene: previewScene.value,
    })
  } catch (e) {
    // 错误提示已由 request 拦截器统一弹出
  } finally {
    previewLoading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <div class="header">
      <h2>规则库管理</h2>
      <div class="header-actions">
        <el-input
          v-model="filters.keyword"
          size="small"
          clearable
          placeholder="编号 / 标题 / 关键词"
          class="keyword"
          @keyup.enter="search"
        />
        <el-select v-model="filters.scope" size="small" clearable placeholder="全部范围" class="filter" @change="search">
          <el-option label="全部" value="ALL" />
          <el-option label="AI 对话" value="CHAT" />
          <el-option label="工单归类" value="TICKET" />
        </el-select>
        <el-select v-model="filters.status" size="small" clearable placeholder="全部状态" class="filter" @change="search">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button size="small" @click="search">查询</el-button>
        <el-button size="small" @click="reset">重置</el-button>
        <el-button size="small" @click="openPreview">命中预览</el-button>
        <el-button type="primary" size="small" @click="openCreate">新增规则</el-button>
      </div>
    </div>

    <el-table :data="list" border>
      <el-table-column prop="code" label="规则编号" width="130" />
      <el-table-column prop="title" label="标题" min-width="160" show-overflow-tooltip />
      <el-table-column label="分类" width="110">
        <template #default="{ row }">{{ categoryText(row.category) }}</template>
      </el-table-column>
      <el-table-column prop="priority" label="优先级" width="80" align="center" />
      <el-table-column label="生效范围" width="100">
        <template #default="{ row }">
          <el-tag :type="scopeTag[row.scope] || 'info'" size="small">
            {{ scopeText[row.scope] || row.scope }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="hitCount" label="命中次数" width="90" align="center" />
      <el-table-column label="最后命中" width="170">
        <template #default="{ row }">{{ formatTime(row.lastHitAt) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="130">
        <template #default="{ row }">
          <el-button size="small" link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button
            size="small"
            link
            :type="row.status === 1 ? 'danger' : 'success'"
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

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑规则' : '新增规则'"
      width="680px"
    >
      <el-form label-width="100px">
        <el-form-item label="规则编号">
          <el-input v-model="form.code" maxlength="32" placeholder="例如 REFUND_03" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.category" style="width: 220px">
            <el-option v-for="item in categories" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="生效范围">
          <el-radio-group v-model="form.scope">
            <el-radio value="ALL">全部</el-radio>
            <el-radio value="CHAT">仅 AI 对话</el-radio>
            <el-radio value="TICKET">仅工单归类</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number v-model="form.priority" :min="0" :max="999" />
          <span class="hint">数值越大越先匹配</span>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="100" placeholder="例如 课程退款规则" />
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="form.keywords" type="textarea" :rows="2" placeholder="逗号分隔，任意命中即匹配" />
        </el-form-item>
        <el-form-item label="排除词">
          <el-input v-model="form.excludeKeywords" type="textarea" :rows="2" placeholder="逗号分隔，命中则跳过该规则（可空）" />
        </el-form-item>
        <el-form-item label="固定话术">
          <el-input v-model="form.answer" type="textarea" :rows="6" placeholder="命中后直接返回给用户的内容" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
          <span v-if="editingId" class="hint">编辑后版本号自动 +1，命中统计保持不变</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="previewVisible" title="规则命中预览" width="720px">
      <el-form label-width="70px">
        <el-form-item label="问题">
          <el-input
            v-model="previewQuestion"
            type="textarea"
            :rows="3"
            placeholder="输入一句用户可能问的话，例如：课程能退款吗"
          />
        </el-form-item>
        <el-form-item label="场景">
          <el-radio-group v-model="previewScene" @change="previewResult = null">
            <el-radio value="CHAT">AI 对话</el-radio>
            <el-radio value="TICKET">工单归类</el-radio>
          </el-radio-group>
          <span class="hint">只计算命中结果，不写命中次数</span>
        </el-form-item>
      </el-form>

      <template v-if="previewResult">
        <el-alert v-if="previewResult.winner" type="success" :closable="false" show-icon class="preview-alert">
          <template #title>
            命中 {{ previewResult.winner.code }} · {{ previewResult.winner.title }}
          </template>
          命中词「{{ previewResult.winner.keyword }}」 · 优先级 {{ previewResult.winner.priority }} ·
          范围 {{ scopeText[previewResult.winner.scope] || previewResult.winner.scope }}
        </el-alert>
        <el-alert
          v-else
          type="warning"
          :closable="false"
          show-icon
          title="没有规则生效，将交给智能体自由回答"
          class="preview-alert"
        />
        <el-table v-if="previewResult.items && previewResult.items.length" :data="previewResult.items" size="small" border>
          <el-table-column prop="code" label="规则" width="130" />
          <el-table-column prop="title" label="标题" min-width="150" show-overflow-tooltip />
          <el-table-column prop="keyword" label="命中词" width="110" />
          <el-table-column prop="priority" label="优先级" width="80" align="center" />
          <el-table-column label="结果" width="140">
            <template #default="{ row }">
              <el-tag v-if="row.selected" type="success" size="small">命中</el-tag>
              <span v-else class="reason">{{ reasonText[row.reason] || row.reason }}</span>
            </template>
          </el-table-column>
        </el-table>
        <div v-else class="hint">没有任何规则命中关键词。</div>
      </template>

      <template #footer>
        <el-button @click="previewVisible = false">关闭</el-button>
        <el-button type="primary" :loading="previewLoading" @click="runPreview">开始预览</el-button>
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
  gap: 12px;
  flex-wrap: wrap;
}

.header-actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

.keyword {
  width: 200px;
}

.filter {
  width: 120px;
}

.hint {
  margin-left: 10px;
  color: #909399;
  font-size: 12px;
}

.pager {
  margin-top: 16px;
  justify-content: flex-end;
}

.preview-alert {
  margin-bottom: 12px;
}

.reason {
  color: #909399;
  font-size: 12px;
}
</style>
