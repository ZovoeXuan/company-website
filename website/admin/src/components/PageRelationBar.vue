<script setup lang="ts">
import { useRouter } from 'vue-router'

export interface RelationLink {
  label: string
  desc?: string
  path: string
}

defineProps<{
  webLabel?: string
  webPath?: string
  relations?: RelationLink[]
}>()

const router = useRouter()
</script>

<template>
  <div v-if="relations && relations.length > 0" class="relation-bar">
    <div class="relation-bar__links">
      <span class="relation-bar__title">关联模块：</span>
      <button
        v-for="rel in relations"
        :key="`${rel.path}-${rel.label}`"
        type="button"
        class="relation-chip"
        :title="rel.desc || rel.label"
        @click="router.push(rel.path)"
      >
        <span class="relation-chip__label">{{ rel.label }}</span>
        <span v-if="rel.desc" class="relation-chip__desc">· {{ rel.desc }}</span>
        <span class="relation-chip__arrow" aria-hidden="true">→</span>
      </button>
    </div>
  </div>
</template>

<style scoped>
.relation-bar {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 10px 14px;
  flex-wrap: wrap;
  padding: 10px 14px;
  margin-bottom: 16px;
  border-radius: 10px;
  background: linear-gradient(135deg, #f8faff 0%, #eff6ff 100%);
  border: 1px solid #dbeafe;
}

.relation-bar__links {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.relation-bar__title {
  font-size: 12px;
  font-weight: 600;
  color: #475569;
}

.relation-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #1e293b;
  font-size: 12px;
  cursor: pointer;
  transition: border-color 0.15s ease, color 0.15s ease, box-shadow 0.15s ease;
}

.relation-chip:hover {
  border-color: #2563eb;
  color: #2563eb;
  box-shadow: 0 2px 8px rgba(37, 99, 235, 0.12);
}

.relation-chip__label {
  font-weight: 600;
}

.relation-chip__desc {
  color: #64748b;
  font-size: 11.5px;
}

.relation-chip__arrow {
  color: #2563eb;
  font-weight: 700;
}
</style>
