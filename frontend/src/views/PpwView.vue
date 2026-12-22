<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>{{ tr("PPW Production Ledger") }}</h2>
        <p>{{ tr("Unfinished production orders from the ERP. Only cycle time, conversion factor, standard output and estimated hours can be edited.") }}</p>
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
      <span class="totals">{{ tr("{0} orders · standard output {1} · {2} h", [rows.length, num(totals.output, 0), num(totals.hours, 1)]) }}</span>
    </div>

    <el-table v-loading="loading" :data="rows" row-key="id" class="table" size="small" height="calc(100vh - 240px)" :empty-text="tr('No unfinished orders')">
      <el-table-column prop="orderNo" :label="tr('Order no.')" width="120" fixed sortable />
      <el-table-column prop="customer" :label="tr('Customer')" width="110" sortable show-overflow-tooltip />
      <el-table-column prop="productCode" :label="tr('Product code')" width="180" sortable show-overflow-tooltip />
      <el-table-column prop="quantity" :label="tr('Order qty')" width="100" align="right" sortable>
        <template #default="{ row }">{{ num(row.quantity, 0) }}</template>
      </el-table-column>
      <el-table-column prop="producedQty" :label="tr('Produced')" width="110" align="right" sortable>
        <template #default="{ row }">
          <span v-if="row.hasWorkOrder">{{ num(row.producedQty, 0) }}</span>
          <span v-else class="muted">{{ tr("Not started") }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="dueDate" :label="tr('Due date')" width="110" sortable>
        <template #default="{ row }"><span :class="{ late: isLate(row) }">{{ row.dueDate }}</span></template>
      </el-table-column>
      <el-table-column prop="description" :label="tr('Description')" min-width="260" show-overflow-tooltip />
      <el-table-column prop="orderDate" :label="tr('Order date')" width="110" sortable />
      <el-table-column prop="customerItem" :label="tr('Customer item no.')" width="130" show-overflow-tooltip />
      <el-table-column prop="salesperson" :label="tr('Salesperson')" width="110" show-overflow-tooltip />
      <el-table-column v-for="c in MANUAL" :key="c.field" :prop="c.field" :label="tr(c.label)" :width="c.width" :fixed="wide && 'right'" align="right" sortable class-name="manual">
        <template #default="{ row }">
          <el-input v-if="isEditing(row, c.field)" :ref="focusInput" v-model="draft" size="small" inputmode="decimal"
            :aria-label="tr(c.label)" @keydown.enter="commit" @keydown.esc="cancel" @blur="commit" />
          <component :is="ledger.canEdit ? 'button' : 'span'" v-else class="value" :class="{ typed: row.manual.includes(c.field) }"
            :title="hint(row, c.field)" @click="ledger.canEdit && start(row, c.field)">{{ num(row[c.field], c.digits) || '—' }}</component>
        </template>
      </el-table-column>
    </el-table>
    <p v-if="ledger?.canEdit" class="legend">{{ tr("Bold values were typed in; the others are calculated. Clear a value to go back to the calculation.") }}</p>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import api from '../api.js'
import { locale, tr } from '../i18n.js'
import { formatTime } from '../utils.js'
import { filterRows, isLate, parseNumber, sumRows } from '../ppw.js'

const MANUAL = [
  { field: 'cycleTime', label: 'Cycle time (s)', width: 105, digits: 2 },
  { field: 'conversionFactor', label: 'Conversion factor', width: 105, digits: 2 },
  { field: 'standardOutput', label: 'Standard output', width: 95, digits: 0 },
  { field: 'estimatedHours', label: 'Estimated hours', width: 105, digits: 2 }
]

const ledger = ref(null)
const loading = ref(true)
const syncing = ref(false)
const search = ref('')
const missingOnly = ref(false)
const editing = ref(null)
// Pinned columns would cover most of a small screen.
const wide = window.innerWidth >= 1200
const draft = ref('')

const rows = computed(() => filterRows(ledger.value?.rows ?? [], search.value, missingOnly.value))
const totals = computed(() => sumRows(rows.value))
const num = (v, digits) => v === null || v === undefined ? ''
  : Number(v).toLocaleString(locale.value === 'en' ? 'en-US' : locale.value, { maximumFractionDigits: digits })

async function load(silent = false) {
  try { ledger.value = await api.get('/ppw', { silent }) } catch { /* api.js already reported it */ } finally { loading.value = false }
}
load()
// Not while a cell is open: a refresh would replace the row being edited.
const timer = setInterval(() => { if (!editing.value && !document.hidden) load(true) }, 60000)
onBeforeUnmount(() => clearInterval(timer))

const isEditing = (row, field) => editing.value?.id === row.id && editing.value.field === field
function start(row, field) {
  draft.value = row[field] === null ? '' : String(row[field])
  editing.value = { id: row.id, field, before: draft.value }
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
  const value = parseNumber(draft.value)
  if (Number.isNaN(value)) return ElMessage.error(tr('Enter a number of 0 or more'))
  try { ledger.value = await api.patch(`/ppw/${cell.id}`, { field: cell.field, value }) } catch { /* reported by api.js */ }
}
function hint(row, field) {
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
.value.typed { color: var(--text-1); font-weight: 600; }
.muted, .legend { color: var(--text-3); font-size: 12px; }
.late { color: var(--danger); font-weight: 600; }
</style>
