<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>{{ tr("PPW Production Ledger") }}</h2>
        <p>{{ tr("Unfinished production orders from the ERP. Columns with a tinted header can be edited.") }}</p>
      </div>
      <div class="sync">
        <span v-if="ledger">{{ ledger.lastSuccessAt ? tr("ERP data from {0}", [formatTime(ledger.lastSuccessAt)]) : tr("No ERP data yet") }}</span>
        <el-button v-if="ledger?.canEdit && ledger.syncEnabled" :icon="Refresh" :loading="syncing" @click="sync">{{ tr("Sync now") }}</el-button>
      </div>
    </div>

    <el-alert v-if="ledger && !ledger.syncEnabled" type="info" :closable="false" show-icon class="alert" :title="tr('The ERP sync is not switched on.')" />
    <el-alert v-else-if="ledger?.syncError" type="warning" :closable="false" show-icon class="alert"
      :title="`${ledger.syncError} (${formatTime(ledger.lastAttemptAt)})`" />

    <div class="bar">
      <el-input v-model="search" :prefix-icon="Search" clearable :placeholder="tr('Order, customer, product…')" class="search" />
      <el-checkbox v-model="missingOnly">{{ tr("Cycle time missing") }}</el-checkbox>
      <el-button v-if="filterCount" size="small" @click="filters = {}">{{ tr("Clear column filters ({0})", [filterCount]) }}</el-button>
      <span class="totals">{{ tr("{0} orders · standard output {1} · {2} h", [rows.length, num(totals.output, 0), num(totals.hours, 1)]) }}</span>
    </div>

    <el-table v-loading="loading" :data="pageRows" row-key="id" class="table" size="small" height="calc(100vh - 290px)" :empty-text="tr(filtering ? 'No orders match the filters' : 'No unfinished orders')"
      @sort-change="({ prop, order }) => { sort = { field: order && prop, descending: order === 'descending' } }">
      <el-table-column v-for="c in COLUMNS" :key="c.field" :prop="c.field" :width="c.width" :fixed="c.first || (wide && c.pinned && 'right')" sortable="custom"
        :align="c.kind === 'number' ? 'right' : 'left'" :class-name="c.edit ? 'manual' : ''" :show-overflow-tooltip="!c.edit">
        <template #header>
          {{ tr(c.label) }}<ColumnFilter v-model="filters[c.field]" :label="tr(c.label)" :kind="c.kind" :options="() => optionsFor(c)" />
        </template>
        <template #default="{ row }">
          <template v-if="c.edit">
            <el-input v-if="isEditing(row, c)" :ref="focusInput" v-model="draft" size="small" :inputmode="c.edit === 'number' ? 'decimal' : 'text'"
              :maxlength="c.edit === 'text' ? 255 : undefined" :list="c.edit === 'text' ? 'ppw-suggestions' : undefined"
              :aria-label="tr(c.label)" @keydown.enter="commit" @keydown.esc="cancel" @blur="commit" />
            <component :is="ledger.canEdit ? 'button' : 'span'" v-else class="value" :class="{ typed: row.manual.includes(c.field), text: c.edit === 'text' }"
              :title="hint(row, c)" @click="ledger.canEdit && start(row, c)">{{ display(row, c) || '—' }}</component>
          </template>
          <span v-else :class="{ late: c.field === 'dueDate' && isLate(row), muted: c.field === 'producedQty' && !row.hasWorkOrder }">{{ display(row, c) }}</span>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination v-model:current-page="page" v-model:page-size="pageSize" class="pages" size="small" layout="sizes, prev, pager, next" :page-sizes="[50, 100, 200]" :total="rows.length" />
    <datalist id="ppw-suggestions"><option v-for="v in suggestions" :key="v" :value="v" /></datalist>
    <p v-if="ledger?.canEdit" class="legend">{{ tr("Bold values were typed in; the others are calculated. Clear a value to go back to the calculation.") }}</p>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import api from '../api.js'
import { locale, tr } from '../i18n.js'
import { formatTime } from '../utils.js'
import ColumnFilter from '../components/ColumnFilter.vue'
import { COLUMNS, filterRows, flatten, isFiltering, isLate, normalizeDate, parseNumber, sortRows, sumRows, valueOptions } from '../ppw.js'

const ledger = ref(null)
const loading = ref(true)
const syncing = ref(false)
const search = ref('')
const missingOnly = ref(false)
const filters = ref({})
const sort = ref({ field: null, descending: false })
const page = ref(1)
const pageSize = ref(100)
const suggestions = ref([])
const editing = ref(null)
// Pinned columns would cover most of a small screen.
const wide = window.innerWidth >= 1200
const draft = ref('')

const totals = computed(() => sumRows(rows.value))
const num = (v, digits) => v === null || v === undefined ? ''
  : Number(v).toLocaleString(locale.value === 'en' ? 'en-US' : locale.value, { maximumFractionDigits: digits })
const display = (row, c) => {
  if (c.field === 'producedQty' && !row.hasWorkOrder) return tr('Not started')
  return c.kind === 'number' ? num(row[c.field], c.digits) : row[c.field] ?? ''
}
const allRows = computed(() => (ledger.value?.rows ?? []).map(flatten))
const visible = (except) => filterRows(allRows.value, { search: search.value, missingOnly: missingOnly.value, filters: filters.value, display, except })
const rows = computed(() => sortRows(visible(), sort.value.field, sort.value.descending))
// Only one page is drawn: with 31 columns, several hundred rows would make editing slow.
const pageRows = computed(() => rows.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const filterCount = computed(() => Object.values(filters.value).filter(isFiltering).length)
const filtering = computed(() => filterCount.value > 0 || missingOnly.value || !!search.value.trim())
const optionsFor = (c) => valueOptions(visible(c.field), c, display)
// Filter values are displayed texts, which change with the language.
watch(locale, () => { filters.value = {} })
watch([search, missingOnly, filters, sort], () => { page.value = 1 }, { deep: true })

async function load(silent = false) {
  try { ledger.value = await api.get('/ppw', { silent }) } catch { /* api.js already reported it */ } finally { loading.value = false }
}
load()
// Not while a cell is open: a refresh would replace the row being edited.
const timer = setInterval(() => { if (!editing.value && !document.hidden) load(true) }, 60000)
onBeforeUnmount(() => clearInterval(timer))

const isEditing = (row, c) => editing.value?.id === row.id && editing.value.column.field === c.field
function start(row, c) {
  const value = row[c.field] ?? null
  draft.value = value === null ? '' : String(value)
  // Offer what is already used in this column, so line groups are spelled the same way everywhere.
  suggestions.value = c.edit === 'text' ? [...new Set(allRows.value.map((r) => r[c.field]).filter(Boolean))].sort().slice(0, 100) : []
  editing.value = { id: row.id, column: c, before: draft.value }
}
// Vue calls this on every re-render, so select only when the cell opens, not after each keystroke.
const focusInput = (el) => nextTick(() => {
  if (!el?.input || document.activeElement === el.input) return
  el.focus()
  el.select()
})
function cancel() { editing.value = null }
async function commit() {
  const cell = editing.value
  if (!cell) return // Enter already closed the cell; ignore the blur that follows
  editing.value = null
  if (draft.value.trim() === cell.before) return
  const { field, edit, dates } = cell.column
  const value = edit === 'number' ? parseNumber(draft.value) : dates ? normalizeDate(draft.value) : draft.value.trim()
  if (Number.isNaN(value)) return ElMessage.error(tr('Enter a number of 0 or more'))
  try { ledger.value = await api.patch(`/ppw/${cell.id}${edit === 'text' ? '/text' : ''}`, { field, value }) } catch { /* reported by api.js */ }
}
function hint(row, { field, edit }) {
  if (field === 'salesPlan') return tr('Taken from the order number. Type a value to replace it, or clear it to go back.')
  if (field === 'packagingDocs' || field === 'bareLampBom') return tr('Filled with the ERP order-entry date. Type a value to replace it, or clear it to go back.')
  if (edit === 'text') return row[field] ?? ''
  if (row.manual.includes(field)) return row.updatedBy ? tr('Typed in. Last change to this row: {0}, {1}', [row.updatedBy, formatTime(row.updatedAt)]) : ''
  if (field === 'cycleTime') return row.cycleInherited ? tr('Latest cycle time entered for this product') : ''
  return tr('Calculated')
}
async function sync() {
  syncing.value = true
  // The ERP read may take up to two minutes.
  try { ledger.value = await api.post('/ppw/sync', null, { timeout: 150000 }) } catch { /* reported by api.js */ } finally { syncing.value = false }
}
</script>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; flex-wrap: wrap; }
.page-head h2 { margin: 0; font-size: 22px; color: var(--text-1); }
.page-head p { margin: 4px 0 14px; color: var(--text-2); }
.sync { display: flex; align-items: center; gap: 12px; color: var(--text-2); font-size: 13px; }
.alert { margin-bottom: 12px; }
.bar { display: flex; align-items: center; gap: 16px; margin-bottom: 10px; flex-wrap: wrap; }
.search { width: 260px; }
.totals { margin-left: auto; color: var(--text-2); font-size: 13px; }
.table { border: 1px solid var(--border); border-radius: 10px; }
.table :deep(th.manual) { background: linear-gradient(var(--accent-soft), var(--accent-soft)), var(--panel); }
.value { border: 0; background: none; padding: 2px 4px; font: inherit; color: var(--text-2); min-width: 48px; text-align: right; border-radius: 4px; }
button.value { cursor: pointer; }
button.value:hover, button.value:focus-visible { background: var(--accent-soft); outline: 1px solid var(--accent); }
.value.text { display: block; width: 100%; text-align: left; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--text-1); }
.pages { margin-top: 10px; justify-content: flex-end; }
.value.typed { color: var(--text-1); font-weight: 600; }
.muted, .legend { color: var(--text-3); font-size: 12px; }
.late { color: var(--danger); font-weight: 600; }
</style>
