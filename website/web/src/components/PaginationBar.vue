<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    page: number
    pageSize: number
    total: number
    variant?: 'default' | 'circle'
    hideTotal?: boolean
    alwaysShow?: boolean
  }>(),
  {
    variant: 'default',
    hideTotal: false,
    alwaysShow: false,
  },
)

const emit = defineEmits<{ change: [page: number] }>()

const pageCount = computed(() => {
  return Math.max(1, Math.ceil(props.total / props.pageSize))
})

const pages = computed(() => {
  const count = pageCount.value
  const current = props.page
  const windowed: number[] = []
  const start = Math.max(1, Math.min(current - 2, count - 5))
  const end = Math.min(count, start + 5)
  for (let i = start; i <= end; i += 1) {
    windowed.push(i)
  }
  return windowed
})

function go(target: number) {
  if (target < 1 || target > pageCount.value || target === props.page) return
  emit('change', target)
}
</script>

<template>
  <nav v-if="alwaysShow ? total > 0 : pageCount > 1" class="pager" :class="`pager--${variant}`" aria-label="分页">
    <button
      type="button"
      class="pager__btn pager__btn--arrow"
      :disabled="page <= 1"
      aria-label="上一页"
      @click="go(page - 1)"
    >
      {{ variant === 'circle' ? '‹' : '上一页' }}
    </button>

    <ul class="pager__list">
      <li v-for="num in pages" :key="num">
        <button
          type="button"
          class="pager__btn pager__btn--num"
          :class="{ 'is-current': num === page }"
          :aria-current="num === page ? 'page' : undefined"
          @click="go(num)"
        >
          {{ num }}
        </button>
      </li>
    </ul>

    <button
      type="button"
      class="pager__btn pager__btn--arrow"
      :disabled="page >= pageCount"
      aria-label="下一页"
      @click="go(page + 1)"
    >
      {{ variant === 'circle' ? '›' : '下一页' }}
    </button>
    <span v-if="!hideTotal && variant !== 'circle'" class="pager__total">共 {{ total }} 条</span>
  </nav>
</template>

<style scoped>
.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 56px;
}

.pager__list {
  display: flex;
  gap: 6px;
  list-style: none;
  margin: 0;
  padding: 0;
}

.pager__btn {
  min-width: 40px;
  height: 40px;
  padding: 0 12px;
  border: 1px solid transparent;
  background: transparent;
  border-radius: 999px;
  font-size: 14px;
  color: var(--c-text-muted);
  cursor: pointer;
  transition: background-color 0.2s ease, color 0.2s ease;
}

.pager__btn:hover:not(:disabled) {
  background: var(--c-surface);
  color: var(--c-text);
}

.pager__btn:disabled {
  color: var(--c-text-subtle);
  cursor: not-allowed;
  opacity: 0.4;
}

.pager__btn.is-current {
  background: var(--c-text);
  color: #fff;
}

.pager__total {
  margin-left: 12px;
  font-size: 12px;
  color: var(--c-text-subtle);
}

/* 纯数字圆点分页（悬浮高亮纯黑底白字） */
.pager--circle {
  margin-top: 38px;
  margin-bottom: 0;
  gap: 20px;
}

.pager--circle .pager__list {
  gap: 4px;
  align-items: center;
}

/* 箭头按钮：默认透明无背景，悬停时变为纯黑实心圆角按钮白字 */
.pager--circle .pager__btn--arrow {
  min-width: 38px;
  width: auto;
  height: 38px;
  font-size: 18px;
  font-weight: bold;
  line-height: 1;
  padding: 0 15px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #333333;
  background: transparent;
  border: 1px solid transparent;
  border-radius: 0.6em;
  cursor: pointer;
  transition: all 0.5s ease;
}

.pager--circle .pager__btn--arrow:hover:not(:disabled) {
  background: #000000;
  color: #ffffff;
  border-color: #000000;
}

.pager--circle .pager__btn--arrow:disabled {
  opacity: 0.25;
  cursor: not-allowed;
  pointer-events: none;
}

/* 页码按钮：默认纯数字无框透明，悬停或激活时均变为纯黑实心圆形白字 */
.pager--circle .pager__btn--num {
  min-width: 38px;
  width: 38px;
  height: 38px;
  line-height: 38px;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  font-size: 16px;
  font-weight: 700;
  color: #333333;
  background: transparent;
  border: 1px solid transparent;
  cursor: pointer;
  transition: all 0.5s ease;
}

.pager--circle .pager__btn--num:hover {
  background: #000000;
  color: #ffffff;
  border-color: #000000;
}

.pager--circle .pager__btn--num.is-current {
  background: #000000;
  color: #ffffff;
  border-color: #000000;
}
</style>
