<template>
  <!-- visible is not bound: a controlled popover stays open on an outside click -->
  <el-popover trigger="click" placement="bottom" :width="270" :persistent="false" @before-enter="open = true" @after-leave="open = false">
    <template #reference>
      <button type="button" class="filter-button" :class="{ active }" :aria-label="tr('Filter {0}', [label])" :title="tr('Filter {0}', [label])" @click.stop>
        <el-icon><Filter /></el-icon>
      </button>
    </template>
    <div class="panel" @click.stop>
      <div v-if="kind === 'number'" class="range">
        <el-input-number :model-value="modelValue?.from" :controls="false" size="small" :placeholder="tr('From')" :aria-label="tr('From')" @update:model-value="change({ from: $event })" />
        <el-input-number :model-value="modelValue?.to" :controls="false" size="small" :placeholder="tr('To')" :aria-label="tr('To')" @update:model-value="change({ to: $event })" />
      </div>
      <div v-else-if="kind === 'date'" class="range">
        <input type="date" :value="modelValue?.from" :aria-label="tr('From')" @change="change({ from: $event.target.value })" />
        <input type="date" :value="modelValue?.to" :aria-label="tr('To')" @change="change({ to: $event.target.value })" />
      </div>
      <el-input v-model="query" size="small" clearable :placeholder="tr('Find a value')" :aria-label="tr('Find a value')" />
      <el-checkbox-group :model-value="modelValue?.values ?? []" class="values" @update:model-value="change({ values: $event })">
        <el-checkbox v-for="o in shown.slice(0, LIMIT)" :key="o.value" :value="o.value" size="small">
          {{ o.value || tr("(Blank)") }} <span class="count">{{ o.count }}</span>
        </el-checkbox>
      </el-checkbox-group>
      <p v-if="!shown.length" class="count">{{ tr("No matching values") }}</p>
      <p v-else-if="shown.length > LIMIT" class="count">{{ tr("{0} more values. Type to narrow the list.", [shown.length - LIMIT]) }}</p>
      <div class="actions">
        <el-button size="small" :disabled="!query || !shown.length" @click="selectShown">{{ tr("Select all found") }}</el-button>
        <el-button size="small" :disabled="!active" @click="emit('update:modelValue', undefined)">{{ tr("Clear this column") }}</el-button>
      </div>
    </div>
  </el-popover>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { Filter } from '@element-plus/icons-vue'
import { tr } from '../i18n.js'
import { isFiltering } from '../ppw.js'

// options is a function so the values are only collected while the list is open.
const props = defineProps({ label: String, kind: String, modelValue: Object, options: Function })
const emit = defineEmits(['update:modelValue'])
const LIMIT = 200

const open = ref(false)
const query = ref('')
watch(open, () => { query.value = '' })
const active = computed(() => isFiltering(props.modelValue))
const shown = computed(() => {
  if (!open.value) return []
  const q = query.value.trim().toLowerCase()
  const chosen = new Set(props.modelValue?.values)
  // Chosen values stay in the list even if another filter hides their rows, so they can be unticked.
  const all = props.options()
  const listed = new Set(all.map((o) => o.value))
  const gone = [...chosen].filter((v) => !listed.has(v)).map((value) => ({ value, count: 0 }))
  return [...gone, ...all].filter((o) => !q || (o.value || tr('(Blank)')).toLowerCase().includes(q))
})
const change = (part) => emit('update:modelValue', { ...props.modelValue, ...part })
const selectShown = () => change({ values: [...new Set([...(props.modelValue?.values ?? []), ...shown.value.map((o) => o.value)])] })
</script>

<style scoped>
.filter-button { border: 0; background: none; padding: 3px; margin-left: 2px; color: var(--text-3); cursor: pointer; border-radius: 4px; vertical-align: middle; line-height: 1; }
.filter-button:hover, .filter-button:focus-visible { background: var(--accent-soft); color: var(--accent); }
.filter-button.active { background: var(--accent); color: #fff; }
.panel { display: flex; flex-direction: column; gap: 8px; }
.range { display: flex; gap: 6px; }
.range > * { flex: 1; min-width: 0; width: auto; }
.range input[type=date] { font: inherit; font-size: 12px; padding: 3px 4px; color: var(--text-1); background: var(--panel); border: 1px solid var(--border); border-radius: 4px; color-scheme: light dark; }
.values { display: flex; flex-direction: column; max-height: 240px; overflow: auto; }
.values :deep(.el-checkbox) { margin-right: 0; flex-shrink: 0; }
.values :deep(.el-checkbox__label) { overflow: hidden; text-overflow: ellipsis; }
.count { color: var(--text-3); font-size: 12px; margin: 0; }
.actions { display: flex; justify-content: space-between; }
</style>
