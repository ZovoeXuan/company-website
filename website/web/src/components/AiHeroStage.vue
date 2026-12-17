<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import AiCardDetailDrawer from '@/components/AiCardDetailDrawer.vue'
import AiMascotCanvas from '@/components/AiMascotCanvas.vue'
import { submitAiFeedback } from '@/api/ai'
import { openConsult } from '@/composables/consult'
import { useAiStream } from '@/composables/useAiStream'
import { useVoiceInput } from '@/composables/useVoiceInput'
import { renderSafeMarkdown } from '@/utils/markdown'
import type {
  AiCitationItem,
  AiDefaultMode,
  AiHistoryTurn,
  AiLeadPrompt,
  AiRecommendedCard,
  MascotMode,
  PublicAiConfig,
} from '@/data/types'

interface ConversationTurn {
  id: string
  question: string
  statusMessage: string
  answer: string
  streaming: boolean
  citations: AiCitationItem[]
  cards: AiRecommendedCard[]
  leadPrompt: AiLeadPrompt | null
  logId: string
  hitStatus: string
  feedback: 'UP' | 'DOWN' | null
  feedbackBusy: boolean
}

const props = withDefaults(
  defineProps<{
    config: PublicAiConfig
    mode: AiDefaultMode
    siteName?: string
    logoUrl?: string | null
    logoAlt?: string
  }>(),
  {
    siteName: '鑫链科技',
    logoUrl: null,
    logoAlt: '鑫链科技',
  },
)

const emit = defineEmits<{
  browse: []
}>()

const { startStream, abort: abortStream, streaming } = useAiStream()

const SESSION_STORAGE_KEY = 'xl_ai_session_id'
function getOrCreateSessionId(): string {
  if (typeof window === 'undefined') return `web-${Date.now()}`
  try {
    const existing = window.sessionStorage.getItem(SESSION_STORAGE_KEY)
    if (existing) return existing
    const fresh =
      typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
        ? `web-${crypto.randomUUID().slice(0, 12)}`
        : `web-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
    window.sessionStorage.setItem(SESSION_STORAGE_KEY, fresh)
    return fresh
  } catch {
    return `web-${Date.now()}`
  }
}

const sessionId = getOrCreateSessionId()
const mascotMode = ref<MascotMode>('idle')
const toastMsg = ref('')
const promptText = ref('')
const turns = ref<ConversationTurn[]>([])
const inputRef = ref<HTMLInputElement | null>(null)
const userScrolledUp = ref(false)
const drawerOpen = ref(false)
const drawerCard = ref<AiRecommendedCard | null>(null)

let moodTimer: number | null = null
let toastTimer: number | null = null
let programScrolling = false

const isChatting = computed(() => turns.value.length > 0)
const isLightTheme = computed(() => (props.config.theme || 'light') !== 'dark')

const orbLiveLabel = computed(() => {
  if (mascotMode.value === 'thinking' || mascotMode.value === 'curious') return '正在匹配方案…'
  if (mascotMode.value === 'speaking') return '正在为您解答…'
  if (mascotMode.value === 'listening') return '正在聆听您说话…'
  return '等待您的回复'
})

const quickPrompts = computed(() =>
  props.config.quickPrompts?.length
    ? props.config.quickPrompts.slice(0, 4)
    : [
        '我想搭建一套物流管理系统',
        'W300 智能手表有哪些核心能力？',
        'AI 声纹质检适合哪些工业场景？',
        '帮我评估适合的数字化方案',
      ],
)

function showToast(msg: string) {
  toastMsg.value = msg
  if (toastTimer !== null) window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => {
    toastMsg.value = ''
  }, 2800)
}

function clearMoodTimer() {
  if (moodTimer !== null) {
    window.clearTimeout(moodTimer)
    moodTimer = null
  }
}

const { listening, voiceEnergy, start: toggleVoice, stop: stopVoice } = useVoiceInput({
  onTranscript(text, isFinal) {
    promptText.value = text
    if (isFinal) {
      stopVoice()
      void submitQuestion(text)
    }
  },
  onNotice(msg) {
    showToast(msg)
    if (!streaming.value) {
      mascotMode.value = 'idle'
    }
  },
})

function handleVoiceToggle() {
  if (streaming.value) return
  if (listening.value) {
    stopVoice()
    mascotMode.value = 'idle'
  } else {
    mascotMode.value = 'listening'
    toggleVoice()
  }
}

function estimateRoughTokens(text: string): number {
  if (!text) return 8
  let tokens = 8
  for (let i = 0; i < text.length; i++) {
    const code = text.charCodeAt(i)
    if (code >= 0x4e00 && code <= 0x9fff) {
      tokens += 1.5
    } else if (code <= 32) {
      tokens += 0.25
    } else {
      tokens += 0.4
    }
  }
  return Math.ceil(tokens)
}

function buildFullHistoryWithinBudget(currentQuery: string): AiHistoryTurn[] {
  const rounds: Array<[AiHistoryTurn, AiHistoryTurn]> = []
  for (const t of turns.value) {
    if (t.question && t.answer) {
      rounds.push([
        { role: 'user', content: t.question },
        { role: 'assistant', content: t.answer },
      ])
    }
  }
  const maxLimit = Math.max(16000, Number(props.config.contextMemoryLimit) || 300000)
  const reserve = estimateRoughTokens(currentQuery) + 8192
  const budget = Math.max(2000, maxLimit - reserve)

  const kept: Array<[AiHistoryTurn, AiHistoryTurn]> = []
  let used = 0
  for (let i = rounds.length - 1; i >= 0; i--) {
    const pair = rounds[i]
    const cost = estimateRoughTokens(pair[0].content) + estimateRoughTokens(pair[1].content)
    if (used + cost > budget && kept.length > 0) break
    kept.unshift(pair)
    used += cost
  }

  const out: AiHistoryTurn[] = []
  for (const pair of kept) {
    out.push(pair[0], pair[1])
  }
  return out
}

function normalizeTitle(raw: string): string {
  return raw
    .toLowerCase()
    .replace(/[\s\p{P}\p{S}]+/gu, '')
    .trim()
}

function bigrams(str: string): Set<string> {
  const set = new Set<string>()
  if (str.length < 2) {
    if (str) set.add(str)
    return set
  }
  for (let i = 0; i < str.length - 1; i++) {
    set.add(str.slice(i, i + 2))
  }
  return set
}

function isSimilarTitle(aRaw: string, bRaw: string): boolean {
  const a = normalizeTitle(aRaw)
  const b = normalizeTitle(bRaw)
  if (!a || !b) return false
  if (a === b) return true
  if (a.length >= 4 && b.length >= 4 && (a.includes(b.slice(0, 4)) || b.includes(a.slice(0, 4)))) {
    return true
  }
  const setA = bigrams(a)
  const setB = bigrams(b)
  let intersect = 0
  for (const g of setA) {
    if (setB.has(g)) intersect++
  }
  const union = setA.size + setB.size - intersect
  return union > 0 && intersect / union >= 0.45
}

const TYPE_PRIORITY: Record<string, number> = {
  BROWSE: 0,
  PRODUCT: 1,
  SERVICE_PAGE: 2,
  CASE: 3,
  NEWS: 4,
  ABOUT: 5,
}

function deduplicateCards(items: AiRecommendedCard[], maxCards = 3): AiRecommendedCard[] {
  if (!Array.isArray(items) || items.length === 0) return []
  const sorted = [...items].sort((a, b) => {
    const pa = TYPE_PRIORITY[a.contentType] ?? 9
    const pb = TYPE_PRIORITY[b.contentType] ?? 9
    return pa - pb
  })

  const picked: AiRecommendedCard[] = []
  const seenCovers = new Set<string>()

  for (const item of sorted) {
    if (picked.length >= maxCards) break
    const coverKey = (item.coverUrl || '').trim().toLowerCase()
    if (coverKey && seenCovers.has(coverKey)) continue
    if (picked.some((existing) => isSimilarTitle(existing.title, item.title))) continue
    if (coverKey) seenCovers.add(coverKey)
    picked.push(item)
  }
  return picked
}

function handleUserWheel(e: WheelEvent) {
  if (!isChatting.value) return
  if (e.deltaY < 0) {
    programScrolling = false
    const distFromBottom =
      document.documentElement.scrollHeight - (window.scrollY + window.innerHeight)
    if (distFromBottom > 40) {
      userScrolledUp.value = true
    }
  }
}

function handleWindowScroll() {
  if (typeof window === 'undefined' || !isChatting.value || programScrolling) return
  const distFromBottom =
    document.documentElement.scrollHeight - (window.scrollY + window.innerHeight)
  if (distFromBottom > 120) {
    userScrolledUp.value = true
  } else if (distFromBottom <= 80) {
    userScrolledUp.value = false
  }
}

function followStreamBottom(smooth = false) {
  if (userScrolledUp.value || typeof window === 'undefined') return
  void nextTick(() => {
    if (userScrolledUp.value) return
    programScrolling = true
    window.scrollTo({
      top: document.documentElement.scrollHeight,
      behavior: smooth ? 'smooth' : 'auto',
    })
    window.setTimeout(() => {
      programScrolling = false
    }, smooth ? 420 : 60)
  })
}

function scrollToBottom() {
  userScrolledUp.value = false
  followStreamBottom(true)
}

async function submitQuestion(rawText?: string) {
  const query = (rawText ?? promptText.value).trim()
  if (!query) {
    showToast('请先输入问题，或点击快捷场景提问')
    inputRef.value?.focus()
    return
  }

  if (listening.value) stopVoice()
  clearMoodTimer()
  userScrolledUp.value = false
  promptText.value = ''

  const history = buildFullHistoryWithinBudget(query)

  const turn: ConversationTurn = {
    id: `turn-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
    question: query,
    statusMessage: '正在理解您的需求并检索方案…',
    answer: '',
    streaming: true,
    citations: [],
    cards: [],
    leadPrompt: null,
    logId: '',
    hitStatus: '',
    feedback: null,
    feedbackBusy: false,
  }
  turns.value.push(turn)
  const activeTurn = turns.value[turns.value.length - 1]
  followStreamBottom(true)

  mascotMode.value = 'curious'

  await startStream(
    {
      sessionId,
      message: query,
      history,
    },
    {
      onStatus(data) {
        activeTurn.statusMessage = data.message || '正在匹配方案…'
        if (data.phase === 'thinking') {
          mascotMode.value = 'thinking'
        }
      },
      onToken(delta) {
        if (mascotMode.value !== 'speaking') {
          mascotMode.value = 'speaking'
        }
        activeTurn.answer += delta
        followStreamBottom(false)
      },
      onCards(items) {
        activeTurn.cards = deduplicateCards(items, 3)
        followStreamBottom(true)
      },
      onLeadPrompt(prompt) {
        if (prompt.enabled) {
          activeTurn.leadPrompt = prompt
          followStreamBottom(true)
        }
      },
      onDone(done) {
        activeTurn.streaming = false
        activeTurn.logId = done.logId
        activeTurn.hitStatus = done.hitStatus
        activeTurn.citations = done.citations || []

        if (done.hitStatus === 'HIT' || activeTurn.cards.length > 0) {
          mascotMode.value = 'happy'
          moodTimer = window.setTimeout(() => {
            if (mascotMode.value === 'happy') mascotMode.value = 'idle'
          }, 1300)
        } else {
          mascotMode.value = 'idle'
        }
        followStreamBottom(true)
      },
      onError(message) {
        activeTurn.streaming = false
        activeTurn.answer = activeTurn.answer || message
        activeTurn.hitStatus = 'ERROR'
        mascotMode.value = 'idle'
        showToast(message)
      },
    },
  )

  if (activeTurn.streaming) {
    activeTurn.streaming = false
    if ((mascotMode.value as MascotMode) !== 'happy') {
      mascotMode.value = 'idle'
    }
  }
}

function handleStopStreaming() {
  abortStream()
  clearMoodTimer()
  const active = turns.value[turns.value.length - 1]
  if (active && active.streaming) {
    active.streaming = false
    if (!active.answer) {
      active.answer = '已停止当前回答，您可以补充提问或开启新对话。'
    }
  }
  mascotMode.value = 'idle'
}

async function handleFeedback(turn: ConversationTurn, fb: 'UP' | 'DOWN') {
  if (!turn.logId || turn.feedbackBusy || turn.feedback === fb) return
  turn.feedbackBusy = true
  try {
    await submitAiFeedback({
      logId: turn.logId,
      sessionId,
      feedback: fb,
    })
    turn.feedback = fb
    showToast(fb === 'UP' ? '感谢反馈，已记录本次解答对您有帮助' : '感谢反馈，我们将持续优化知识库回答质量')
  } catch {
    showToast('反馈记录失败，请稍后重试')
  } finally {
    turn.feedbackBusy = false
  }
}

function handleOpenConsult(turn?: ConversationTurn) {
  const fallbackDemand = turn
    ? `客户通过官网 AI 顾问咨询：${turn.question}`
    : '客户通过官网 AI 顾问预约方案演示与咨询'
  openConsult({
    sourcePosition: 'AI_AGENT',
    title: turn?.leadPrompt?.title || '预约方案演示与咨询',
    prefillDemand: turn?.leadPrompt?.prefillDemand || fallbackDemand,
  })
}

function openCardDrawer(card: AiRecommendedCard) {
  drawerCard.value = card
  drawerOpen.value = true
}

function handleDrawerConsult(card: AiRecommendedCard) {
  drawerOpen.value = false
  openConsult({
    sourcePosition: 'AI_AGENT',
    contentType: card.contentType,
    contentId: card.id,
    title: '预约方案演示与咨询',
    prefillDemand: `客户通过 AI 顾问查看「${card.title}」并申请演示咨询`,
  })
}

function resetToPureIdle() {
  abortStream()
  stopVoice()
  clearMoodTimer()
  drawerOpen.value = false
  userScrolledUp.value = false
  turns.value = []
  mascotMode.value = 'idle'
  if (typeof window !== 'undefined') {
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }
}

function cardTypeLabel(contentType: string): string {
  switch (contentType) {
    case 'BROWSE':
      return '官网自由浏览'
    case 'PRODUCT':
      return '核心产品'
    case 'SERVICE_PAGE':
      return '专题方案'
    case 'CASE':
      return '客户案例'
    case 'NEWS':
      return '企业资讯'
    case 'ABOUT':
      return '关于鑫链'
    default:
      return '官方推荐'
  }
}

onMounted(() => {
  if (typeof window !== 'undefined') {
    window.addEventListener('scroll', handleWindowScroll, { passive: true })
    window.addEventListener('wheel', handleUserWheel, { passive: true })
  }
})

onBeforeUnmount(() => {
  clearMoodTimer()
  if (toastTimer !== null) window.clearTimeout(toastTimer)
  if (typeof window !== 'undefined') {
    window.removeEventListener('scroll', handleWindowScroll)
    window.removeEventListener('wheel', handleUserWheel)
  }
})
</script>

<template>
  <section
    class="ai-stage"
    :class="{
      'ai-stage--fullscreen': mode === 'FULLSCREEN_AI',
      'ai-stage--hybrid': mode === 'HYBRID',
      'ai-stage--dark': !isLightTheme,
      'is-chatting': isChatting,
    }"
    aria-label="鑫链科技 AI 顾问领航舞台"
  >
    <div class="ai-stage__glow" aria-hidden="true"></div>

    <div v-if="toastMsg" class="ai-toast" role="status" aria-live="polite">
      {{ toastMsg }}
    </div>

    <!-- Minimal top-right action bar (ONLY 自由浏览 ↗) -->
    <div class="ai-topbar">
      <div class="ai-topbar__inner">
        <button type="button" class="ai-browse-pill" @click="emit('browse')">
          <span>自由浏览</span>
          <span aria-hidden="true">↗</span>
        </button>
      </div>
    </div>

    <div class="ai-stage__main">
      <div class="ai-workspace" :class="{ 'is-chatting': isChatting }">
        <!-- Mascot Column (Sticky when chatting on >= 768px) -->
        <div class="ai-mascot-col">
          <div class="ai-mascot-anchor">
            <div
              class="ai-mascot-glow"
              :class="`is-${mascotMode}`"
              aria-hidden="true"
            ></div>
            <div class="ai-mascot-frame">
              <AiMascotCanvas
                :mode="mascotMode"
                :theme="isLightTheme ? 'light' : 'dark'"
                :energy="listening ? voiceEnergy : undefined"
              />
            </div>
          </div>

          <p v-if="isChatting" class="ai-orb-status" aria-live="polite">
            <span class="ai-orb-status__dot" :class="`is-${mascotMode}`" aria-hidden="true"></span>
            <span>{{ orbLiveLabel }}</span>
          </p>

          <button
            v-if="isChatting"
            type="button"
            class="ai-reset-btn"
            @click="resetToPureIdle"
          >
            ← 返回
          </button>
        </div>

        <!-- Idle Hero Copy & Quick Prompts -->
        <div v-if="!isChatting" class="ai-idle-intro">
          <h1 class="ai-idle-intro__title">
            {{ config.welcomeTitle || '您好，我是鑫链科技 AI 顾问' }}
          </h1>

          <div class="ai-quick-list" role="list" aria-label="快捷提问场景">
            <button
              v-for="(q, idx) in quickPrompts"
              :key="idx"
              type="button"
              class="ai-quick-chip"
              @click="submitQuestion(q)"
            >
              {{ q }}
            </button>
          </div>
        </div>

        <!-- Unified Continuous Right Conversation Container -->
        <div v-else class="ai-chat-card" aria-live="polite">
          <div
            v-for="(turn, tIdx) in turns"
            :key="turn.id"
            class="ai-turn"
            :class="{ 'ai-turn--divided': tIdx > 0 }"
          >
            <div class="ai-turn__q">
              <span class="ai-turn__q-badge">访客提问</span>
              <strong class="ai-turn__q-text">{{ turn.question }}</strong>
            </div>

            <div class="ai-turn__a">
              <!-- eslint-disable-next-line vue/no-v-html -->
              <div
                v-if="turn.answer"
                class="ai-md"
                v-html="renderSafeMarkdown(turn.answer)"
              ></div>
              <div v-else class="ai-turn__a-loading">
                <span>{{ turn.statusMessage }}</span>
              </div>
              <span v-if="turn.streaming" class="ai-cursor" aria-hidden="true"></span>
            </div>

            <!-- Dynamic Pop-out Cards Below Answer (Click opens right-side detail drawer) -->
            <div v-if="turn.cards.length > 0 && !turn.streaming" class="ai-cards-grid">
              <template v-for="(card, cIdx) in turn.cards" :key="`${card.contentType}-${card.id}`">
                <button
                  v-if="card.contentType === 'BROWSE' || card.url === '/?mode=browse'"
                  type="button"
                  class="ai-rec-card ai-rec-card--browse"
                  :style="{ '--card-idx': cIdx }"
                  @click="emit('browse')"
                >
                  <div class="ai-rec-card__body">
                    <div class="ai-rec-card__meta">
                      <span class="ai-rec-card__type">{{ cardTypeLabel(card.contentType) }}</span>
                      <span v-if="card.reason" class="ai-rec-card__reason">{{ card.reason }}</span>
                    </div>
                    <h3 class="ai-rec-card__title">{{ card.title }}</h3>
                    <p v-if="card.summary" class="ai-rec-card__desc">{{ card.summary }}</p>
                    <span class="ai-rec-card__more">进入原版官网 · 自由浏览模式 ↗</span>
                  </div>
                </button>

                <button
                  v-else
                  type="button"
                  class="ai-rec-card"
                  :style="{ '--card-idx': cIdx }"
                  @click="openCardDrawer(card)"
                >
                  <div v-if="card.coverUrl" class="ai-rec-card__media">
                    <img :src="card.coverUrl" :alt="card.title" loading="lazy" />
                  </div>
                  <div class="ai-rec-card__body">
                    <div class="ai-rec-card__meta">
                      <span class="ai-rec-card__type">{{ cardTypeLabel(card.contentType) }}</span>
                      <span v-if="card.reason" class="ai-rec-card__reason">{{ card.reason }}</span>
                    </div>
                    <h3 class="ai-rec-card__title">{{ card.title }}</h3>
                    <p v-if="card.summary" class="ai-rec-card__desc">{{ card.summary }}</p>
                    <span class="ai-rec-card__more">展开详情 ↗</span>
                  </div>
                </button>
              </template>
            </div>

            <!-- Lead CTA & Feedback Bar -->
            <div v-if="!turn.streaming" class="ai-turn__foot">
              <div class="ai-turn__cta-group">
                <button
                  type="button"
                  class="ai-consult-btn"
                  @click="handleOpenConsult(turn)"
                >
                  {{ turn.leadPrompt?.enabled ? (turn.leadPrompt.title || '预约专属方案演示') : '预约方案演示' }}
                </button>
              </div>

              <div v-if="turn.logId" class="ai-feedback">
                <span class="ai-feedback__hint">解答是否有帮助？</span>
                <button
                  type="button"
                  class="ai-feedback__btn"
                  :class="{ 'is-active': turn.feedback === 'UP' }"
                  :disabled="turn.feedbackBusy"
                  aria-label="有帮助"
                  @click="handleFeedback(turn, 'UP')"
                >
                  👍 {{ turn.feedback === 'UP' ? '已赞' : '有帮助' }}
                </button>
                <button
                  type="button"
                  class="ai-feedback__btn"
                  :class="{ 'is-active': turn.feedback === 'DOWN' }"
                  :disabled="turn.feedbackBusy"
                  aria-label="待改进"
                  @click="handleFeedback(turn, 'DOWN')"
                >
                  👎 {{ turn.feedback === 'DOWN' ? '已反馈' : '待改进' }}
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- Scroll to bottom floating cue above frosted dock -->
      <Transition name="ai-jump">
        <button
          v-if="isChatting && userScrolledUp"
          type="button"
          class="ai-jump-bottom"
          @click="scrollToBottom"
        >
          ↓ 回到底部
        </button>
      </Transition>

      <!-- Prompt Input Dock (Fixed Frosted-Glass Bar when chatting) -->
      <div class="ai-dock" :class="{ 'ai-dock--fixed': isChatting }">
        <div class="ai-dock__inner">
          <form class="ai-prompt-bar" autocomplete="off" @submit.prevent="submitQuestion()">
            <input
              ref="inputRef"
              v-model="promptText"
              class="ai-prompt-input"
              type="text"
              maxlength="500"
              :disabled="streaming"
              placeholder=""
              aria-label="输入问题"
            />
            <button
              v-if="config.voiceEnabled"
              type="button"
              class="ai-voice-btn"
              :class="{ 'is-recording': listening }"
              :disabled="streaming"
              :title="listening ? '点击停止语音输入' : '语音输入提问'"
              aria-label="语音输入提问"
              @click="handleVoiceToggle"
            >
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <path d="M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z" />
                <path d="M19 10v2a7 7 0 0 1-14 0v-2" />
                <line x1="12" y1="19" x2="12" y2="22" />
              </svg>
            </button>
            <button
              v-if="streaming"
              type="button"
              class="ai-stop-btn"
              @click="handleStopStreaming"
            >
              停止生成
            </button>
            <button v-else type="submit" class="ai-send-btn">
              发送
            </button>
          </form>

          <button
            v-if="isChatting"
            type="button"
            class="ai-new-chat-btn"
            @click="resetToPureIdle"
          >
            新对话
          </button>
        </div>

        <button
          v-if="mode === 'HYBRID' && !isChatting"
          type="button"
          class="ai-scroll-cue"
          @click="emit('browse')"
        >
          <span>向下探索完整官网</span>
          <span class="ai-scroll-cue__arrow" aria-hidden="true">↓</span>
        </button>
      </div>
    </div>

    <AiCardDetailDrawer
      :open="drawerOpen"
      :card="drawerCard"
      @close="drawerOpen = false"
      @consult="handleDrawerConsult"
    />
  </section>
</template>

<style scoped>
.ai-stage {
  --ai-bg: #f6f7f9;
  --ai-surface: rgba(255, 255, 255, 0.9);
  --ai-card: rgba(255, 255, 255, 0.98);
  --ai-border: rgba(15, 23, 42, 0.09);
  --ai-border-strong: rgba(15, 23, 42, 0.18);
  --ai-text: #0f172a;
  --ai-muted: #475569;
  --ai-subtle: #64748b;
  --ai-primary-bg: #0a0b0f;
  --ai-primary-text: #ffffff;
  --ai-shadow: 0 14px 36px rgba(15, 23, 42, 0.07);

  position: relative;
  width: 100%;
  min-height: 100dvh;
  background: var(--ai-bg);
  color: var(--ai-text);
  display: flex;
  flex-direction: column;
  overflow-x: clip;
}

.ai-stage--hybrid {
  padding-top: var(--header-height, 88px);
  border-bottom: 1px solid var(--ai-border);
}

.ai-stage--fullscreen {
  padding-top: 0;
}

.ai-stage--dark {
  --ai-bg: #06070c;
  --ai-surface: rgba(14, 17, 26, 0.84);
  --ai-card: rgba(17, 21, 33, 0.9);
  --ai-border: rgba(255, 255, 255, 0.12);
  --ai-border-strong: rgba(255, 255, 255, 0.24);
  --ai-text: #f8fafc;
  --ai-muted: rgba(226, 232, 240, 0.78);
  --ai-subtle: rgba(148, 163, 184, 0.75);
  --ai-primary-bg: #ffffff;
  --ai-primary-text: #06070c;
  --ai-shadow: 0 20px 50px rgba(0, 0, 0, 0.45);
}

.ai-stage__glow {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background: radial-gradient(54% 46% at 50% 38%, rgba(15, 23, 42, 0.03) 0%, rgba(246, 247, 249, 0) 76%);
}

.ai-stage--dark .ai-stage__glow {
  background: radial-gradient(54% 46% at 50% 38%, rgba(56, 189, 248, 0.11) 0%, rgba(6, 7, 12, 0) 76%);
}

.ai-toast {
  position: fixed;
  top: 24px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 80;
  padding: 9px 18px;
  border-radius: 999px;
  background: var(--ai-primary-bg);
  color: var(--ai-primary-text);
  font-size: 13px;
  box-shadow: var(--ai-shadow);
  max-width: calc(100vw - 32px);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ai-stage--hybrid .ai-toast {
  top: 98px;
}

/* Minimal top-right bar with ONLY 自由浏览 ↗ */
.ai-topbar {
  position: relative;
  z-index: 5;
  width: 100%;
  padding: 20px 32px 0;
}

.ai-topbar__inner {
  max-width: 1220px;
  margin: 0 auto;
  display: flex;
  align-items: center;
  justify-content: flex-end;
}

.ai-browse-pill {
  appearance: none;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 16px;
  border-radius: 999px;
  border: 1px solid var(--ai-border-strong);
  background: var(--ai-surface);
  color: var(--ai-text);
  font-family: inherit;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: transform 0.2s ease, border-color 0.2s ease;
}

.ai-browse-pill:hover {
  transform: translateY(-1px);
  border-color: var(--ai-text);
}

/* Main Stage */
.ai-stage__main {
  position: relative;
  z-index: 3;
  flex: 1;
  width: 100%;
  max-width: 1180px;
  margin: 0 auto;
  padding: 16px 24px 28px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 24px;
}

.ai-stage.is-chatting .ai-stage__main {
  padding-bottom: 152px;
}

.ai-workspace {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 100%;
}

.ai-workspace.is-chatting {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  gap: 32px;
  align-items: start;
  padding-top: 12px;
}

.ai-mascot-col {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.ai-workspace.is-chatting .ai-mascot-col {
  position: sticky;
  top: 96px;
  align-self: flex-start;
}

.ai-mascot-anchor {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
}

/* Subtle NOMI-like breathing radial under-glow beneath the sphere */
.ai-mascot-glow {
  position: absolute;
  inset: 14%;
  border-radius: 50%;
  pointer-events: none;
  background: radial-gradient(circle, rgba(37, 99, 235, 0.14) 0%, rgba(15, 23, 42, 0.06) 45%, transparent 72%);
  filter: blur(12px);
  animation: aiBreathIdle 4s ease-in-out infinite;
  transition: opacity 0.35s ease;
}

.ai-mascot-glow.is-thinking,
.ai-mascot-glow.is-curious {
  background: radial-gradient(circle, rgba(37, 99, 235, 0.28) 0%, rgba(56, 189, 248, 0.12) 48%, transparent 74%);
  animation: aiBreathThink 1.6s ease-in-out infinite;
}

.ai-mascot-glow.is-speaking,
.ai-mascot-glow.is-listening {
  background: radial-gradient(circle, rgba(37, 99, 235, 0.24) 0%, rgba(15, 23, 42, 0.1) 46%, transparent 72%);
  animation: aiBreathSpeak 1.1s ease-in-out infinite;
}

.ai-mascot-glow.is-happy {
  background: radial-gradient(circle, rgba(16, 185, 129, 0.22) 0%, rgba(37, 99, 235, 0.1) 48%, transparent 72%);
}

@keyframes aiBreathIdle {
  0%, 100% { transform: scale(0.94); opacity: 0.55; }
  50% { transform: scale(1.04); opacity: 0.82; }
}

@keyframes aiBreathThink {
  0%, 100% { transform: scale(0.96); opacity: 0.65; }
  50% { transform: scale(1.12); opacity: 1; }
}

@keyframes aiBreathSpeak {
  0%, 100% { transform: scale(0.98); opacity: 0.72; }
  50% { transform: scale(1.09); opacity: 0.96; }
}

.ai-mascot-frame {
  position: relative;
  z-index: 1;
  width: 248px;
  height: 248px;
  transition: width 0.45s cubic-bezier(0.22, 1, 0.36, 1), height 0.45s cubic-bezier(0.22, 1, 0.36, 1);
}

.ai-workspace.is-chatting .ai-mascot-frame {
  width: 176px;
  height: 176px;
}

.ai-orb-status {
  margin: 4px 0 0;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--ai-subtle);
  letter-spacing: 0.01em;
}

.ai-orb-status__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #94a3b8;
  transition: background-color 0.25s ease;
}

.ai-orb-status__dot.is-thinking,
.ai-orb-status__dot.is-curious,
.ai-orb-status__dot.is-speaking,
.ai-orb-status__dot.is-listening {
  background: var(--c-brand, #2563eb);
  animation: aiDotPulse 1.3s ease-in-out infinite;
}

.ai-orb-status__dot.is-happy {
  background: #10b981;
}

@keyframes aiDotPulse {
  0%, 100% { transform: scale(0.9); opacity: 0.6; }
  50% { transform: scale(1.25); opacity: 1; }
}

.ai-reset-btn {
  margin-top: 10px;
  appearance: none;
  border: 1px solid var(--ai-border);
  background: var(--ai-surface);
  color: var(--ai-muted);
  font-family: inherit;
  font-size: 12.5px;
  padding: 7px 16px;
  border-radius: 999px;
  cursor: pointer;
  transition: border-color 0.2s ease, color 0.2s ease;
}

.ai-reset-btn:hover {
  color: var(--ai-text);
  border-color: var(--ai-border-strong);
}

/* Idle Intro */
.ai-idle-intro {
  margin-top: 10px;
  text-align: center;
  max-width: 720px;
}

.ai-idle-intro__title {
  font-size: clamp(24px, 2.8vw, 34px);
  font-weight: 700;
  line-height: 1.3;
  letter-spacing: -0.02em;
  color: var(--ai-text);
  margin: 0;
}

.ai-quick-list {
  margin-top: 22px;
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
}

.ai-quick-chip {
  appearance: none;
  border: 1px solid var(--ai-border);
  background: var(--ai-surface);
  color: var(--ai-text);
  font-family: inherit;
  font-size: 13px;
  padding: 9px 17px;
  border-radius: 999px;
  cursor: pointer;
  box-shadow: var(--ai-shadow);
  transition: transform 0.2s ease, border-color 0.2s ease;
}

.ai-quick-chip:hover {
  transform: translateY(-2px);
  border-color: var(--ai-border-strong);
}

/* Unified Continuous Right Conversation Card */
.ai-chat-card {
  width: 100%;
  background: var(--ai-card);
  border: 1px solid var(--ai-border);
  border-radius: 14px;
  padding: 26px 28px;
  box-shadow: var(--ai-shadow);
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.ai-turn {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.ai-turn--divided {
  padding-top: 24px;
  border-top: 1px solid var(--ai-border);
}

.ai-turn__q {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--ai-border);
}

.ai-turn__q-badge {
  font-size: 11.5px;
  color: var(--ai-subtle);
  padding: 2px 8px;
  border: 1px solid var(--ai-border);
  border-radius: 4px;
}

.ai-turn__q-text {
  font-size: 15px;
  font-weight: 600;
  color: var(--ai-text);
}

.ai-turn__a {
  font-size: 15px;
  line-height: 1.8;
  color: var(--ai-text);
}

.ai-turn__a-loading {
  display: inline;
  color: var(--ai-subtle);
}

/* Markdown Typography inside .ai-md */
.ai-md {
  word-break: break-word;
  overflow-wrap: anywhere;
}

.ai-md :deep(p) {
  margin: 0 0 10px;
}

.ai-md :deep(p:last-child) {
  margin-bottom: 0;
}

.ai-md :deep(h1),
.ai-md :deep(h2),
.ai-md :deep(h3),
.ai-md :deep(h4) {
  margin: 16px 0 8px;
  font-weight: 700;
  line-height: 1.4;
  color: var(--ai-text);
}

.ai-md :deep(h1:first-child),
.ai-md :deep(h2:first-child),
.ai-md :deep(h3:first-child),
.ai-md :deep(h4:first-child) {
  margin-top: 0;
}

.ai-md :deep(h1) { font-size: 20px; }
.ai-md :deep(h2) { font-size: 18px; }
.ai-md :deep(h3) { font-size: 16px; }
.ai-md :deep(h4) { font-size: 15px; }

.ai-md :deep(ul),
.ai-md :deep(ol) {
  margin: 8px 0 12px;
  padding-left: 22px;
}

.ai-md :deep(li) {
  margin-bottom: 6px;
}

.ai-md :deep(blockquote) {
  margin: 10px 0 12px;
  padding: 8px 14px;
  border-left: 3px solid var(--c-brand, #2563eb);
  background: rgba(15, 23, 42, 0.03);
  color: var(--ai-muted);
}

.ai-md :deep(pre) {
  margin: 10px 0 12px;
  padding: 12px 14px;
  background: #0f172a;
  color: #f8fafc;
  overflow-x: auto;
  font-size: 13px;
  line-height: 1.6;
}

.ai-md :deep(code) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 0.9em;
  padding: 1px 5px;
  background: rgba(15, 23, 42, 0.06);
  border-radius: 4px;
}

.ai-md :deep(pre code) {
  padding: 0;
  background: transparent;
}

.ai-md :deep(.md-table-wrap) {
  width: 100%;
  overflow-x: auto;
  margin: 12px 0 14px;
  border: 1px solid var(--ai-border);
}

.ai-md :deep(table) {
  width: 100%;
  border-collapse: collapse;
  font-size: 13.5px;
  line-height: 1.6;
  min-width: 360px;
}

.ai-md :deep(th),
.ai-md :deep(td) {
  padding: 9px 12px;
  border: 1px solid var(--ai-border);
  vertical-align: top;
}

.ai-md :deep(th) {
  background: #f8fafc;
  font-weight: 600;
  color: #0f172a;
}

.ai-stage--dark .ai-md :deep(th) {
  background: rgba(255, 255, 255, 0.06);
  color: #f8fafc;
}

.ai-md :deep(hr) {
  border: none;
  border-top: 1px solid var(--ai-border);
  margin: 14px 0;
}

.ai-md :deep(strong) {
  font-weight: 700;
  color: var(--ai-text);
}

.ai-md :deep(a) {
  color: var(--c-brand, #2563eb);
  text-decoration: underline;
}

.ai-cursor {
  display: inline-block;
  width: 2px;
  height: 15px;
  background: var(--c-brand, #2563eb);
  vertical-align: -2px;
  margin-left: 4px;
  animation: aiBlink 0.9s steps(1) infinite;
}

@keyframes aiBlink {
  0%, 50% { opacity: 1; }
  51%, 100% { opacity: 0; }
}

/* Recommended CMS Cards: staggered pop-in + strictly border-radius: 0 */
@keyframes aiCardPopIn {
  0% {
    opacity: 0;
    transform: translateY(14px) scale(0.97);
  }
  100% {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

.ai-cards-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
  gap: 14px;
}

.ai-rec-card {
  appearance: none;
  text-align: left;
  font-family: inherit;
  display: flex;
  flex-direction: column;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 0;
  text-decoration: none;
  color: #0f172a;
  overflow: hidden;
  cursor: pointer;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.05);
  animation: aiCardPopIn 0.42s cubic-bezier(0.22, 1, 0.36, 1) both;
  animation-delay: calc(var(--card-idx, 0) * 90ms);
  transition: border-color 0.2s ease, transform 0.2s ease, box-shadow 0.2s ease;
}

.ai-rec-card:hover {
  border-color: var(--c-brand, #2563eb);
  transform: translateY(-2px);
  box-shadow: 0 12px 28px rgba(15, 23, 42, 0.09);
}

.ai-rec-card--browse {
  background: #0a0b0f;
  border-color: #0a0b0f;
  color: #ffffff;
}

.ai-rec-card--browse:hover {
  background: #141821;
  border-color: var(--c-brand, #2563eb);
}

.ai-rec-card--browse .ai-rec-card__type {
  color: #93c5fd;
}

.ai-rec-card--browse .ai-rec-card__reason {
  color: #94a3b8;
}

.ai-rec-card--browse .ai-rec-card__title {
  color: #ffffff;
}

.ai-rec-card--browse .ai-rec-card__desc {
  color: #cbd5e1;
}

.ai-rec-card--browse .ai-rec-card__more {
  color: #ffffff;
}

.ai-rec-card__media {
  width: 100%;
  height: 118px;
  background: #f1f5f9;
  overflow: hidden;
}

.ai-rec-card__media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 0;
  display: block;
}

.ai-rec-card__body {
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  flex: 1;
  min-width: 0;
}

.ai-rec-card__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 11.5px;
  min-width: 0;
}

.ai-rec-card__type {
  color: var(--c-brand, #2563eb);
  font-weight: 600;
  white-space: nowrap;
  flex-shrink: 0;
}

.ai-rec-card__reason {
  color: #64748b;
  min-width: 0;
  flex: 1;
  text-align: right;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-rec-card__title {
  margin: 0;
  font-size: 14.5px;
  font-weight: 700;
  line-height: 1.4;
  color: #0f172a;
}

.ai-rec-card__desc {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.55;
  color: #475569;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.ai-rec-card__more {
  margin-top: auto;
  padding-top: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--c-brand, #2563eb);
}

.ai-turn__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  padding: 4px 2px;
}

.ai-consult-btn {
  appearance: none;
  border: none;
  background: var(--ai-primary-bg);
  color: var(--ai-primary-text);
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  padding: 9px 18px;
  border-radius: 999px;
  cursor: pointer;
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.ai-consult-btn:hover {
  opacity: 0.9;
  transform: translateY(-1px);
}

.ai-feedback {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.ai-feedback__hint {
  font-size: 12px;
  color: var(--ai-subtle);
}

.ai-feedback__btn {
  appearance: none;
  border: 1px solid var(--ai-border);
  background: var(--ai-surface);
  color: var(--ai-muted);
  font-family: inherit;
  font-size: 12px;
  padding: 5px 11px;
  border-radius: 999px;
  cursor: pointer;
  transition: border-color 0.2s ease, color 0.2s ease, background-color 0.2s ease;
}

.ai-feedback__btn:hover:not(:disabled),
.ai-feedback__btn.is-active {
  border-color: var(--c-brand, #2563eb);
  color: var(--c-brand, #2563eb);
  background: rgba(37, 99, 235, 0.08);
}

/* Jump to bottom cue */
.ai-jump-bottom {
  position: fixed;
  right: 24px;
  bottom: 92px;
  z-index: 45;
  appearance: none;
  border: 1px solid var(--ai-border-strong);
  background: rgba(255, 255, 255, 0.94);
  color: var(--ai-text);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  padding: 8px 14px;
  border-radius: 999px;
  cursor: pointer;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.14);
  backdrop-filter: blur(10px);
  -webkit-backdrop-filter: blur(10px);
  transition: transform 0.2s ease, border-color 0.2s ease;
}

.ai-jump-bottom:hover {
  transform: translateY(-2px);
  border-color: var(--c-brand, #2563eb);
}

.ai-jump-enter-active,
.ai-jump-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.ai-jump-enter-from,
.ai-jump-leave-to {
  opacity: 0;
  transform: translateY(8px);
}

/* Input Dock + Transparent Floating Chatting Dock */
.ai-dock {
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.ai-dock--fixed {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 40;
  padding: 12px 20px 18px;
  background: transparent;
  border-top: none;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  box-shadow: none;
  pointer-events: none;
}

.ai-dock__inner {
  width: 100%;
  max-width: 780px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  pointer-events: auto;
}

.ai-prompt-bar {
  flex: 1;
  min-width: 0;
  max-width: 680px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 9px 7px 18px;
  border-radius: 999px;
  background: var(--ai-card);
  border: 1px solid var(--ai-border-strong);
  box-shadow: var(--ai-shadow);
  transition: border-color 0.2s ease;
}

.ai-prompt-bar:focus-within {
  border-color: var(--c-brand, #2563eb);
}

.ai-prompt-input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  background: transparent;
  color: var(--ai-text);
  font-family: inherit;
  font-size: 14.5px;
}

.ai-voice-btn {
  appearance: none;
  width: 38px;
  height: 38px;
  border-radius: 50%;
  border: 1px solid var(--ai-border);
  background: rgba(15, 23, 42, 0.04);
  color: var(--ai-muted);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
  transition: all 0.2s ease;
}

.ai-voice-btn:hover:not(:disabled) {
  color: var(--ai-text);
  border-color: var(--ai-border-strong);
}

.ai-voice-btn.is-recording {
  color: var(--c-brand, #2563eb);
  border-color: var(--c-brand, #2563eb);
  background: rgba(37, 99, 235, 0.12);
}

.ai-stop-btn {
  appearance: none;
  height: 36px;
  padding: 0 13px;
  border-radius: 999px;
  border: 1px solid #ef4444;
  background: #fef2f2;
  color: #dc2626;
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
  transition: background-color 0.2s ease;
}

.ai-stop-btn:hover {
  background: #fee2e2;
}

.ai-send-btn {
  appearance: none;
  height: 38px;
  padding: 0 18px;
  border-radius: 999px;
  border: none;
  background: var(--ai-primary-bg);
  color: var(--ai-primary-text);
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  flex-shrink: 0;
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.ai-send-btn:hover:not(:disabled) {
  opacity: 0.9;
  transform: translateY(-1px);
}

.ai-send-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.ai-new-chat-btn {
  appearance: none;
  height: 40px;
  padding: 0 14px;
  border-radius: 999px;
  border: 1px solid var(--ai-border-strong);
  background: var(--ai-surface);
  color: var(--ai-text);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 500;
  white-space: nowrap;
  cursor: pointer;
  flex-shrink: 0;
  transition: border-color 0.2s ease, transform 0.2s ease;
}

.ai-new-chat-btn:hover {
  border-color: var(--ai-text);
  transform: translateY(-1px);
}

.ai-scroll-cue {
  appearance: none;
  border: none;
  background: transparent;
  color: var(--ai-subtle);
  font-family: inherit;
  font-size: 12.5px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  cursor: pointer;
  transition: color 0.2s ease, transform 0.2s ease;
}

.ai-scroll-cue:hover {
  color: var(--ai-text);
  transform: translateY(2px);
}

.ai-scroll-cue__arrow {
  display: inline-block;
  animation: aiFloatCue 1.8s ease-in-out infinite;
}

@keyframes aiFloatCue {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(3px); }
}

@media (max-width: 767px) {
  .ai-stage--hybrid {
    padding-top: var(--header-height, 64px);
  }

  .ai-topbar {
    padding: 14px 16px 0;
  }

  .ai-stage__main {
    padding: 10px 14px 18px;
    gap: 16px;
  }

  .ai-stage.is-chatting .ai-stage__main {
    padding-bottom: 148px;
  }

  .ai-workspace.is-chatting {
    grid-template-columns: 1fr;
    gap: 16px;
  }

  .ai-workspace.is-chatting .ai-mascot-col {
    position: static;
  }

  .ai-mascot-frame {
    width: 184px;
    height: 184px;
  }

  .ai-workspace.is-chatting .ai-mascot-frame {
    width: 144px;
    height: 144px;
  }

  .ai-quick-list {
    gap: 8px;
  }

  .ai-quick-chip {
    font-size: 12px;
    padding: 7px 12px;
  }

  .ai-chat-card {
    padding: 18px 16px;
    gap: 18px;
  }

  .ai-dock--fixed {
    padding: 10px 12px 14px;
  }

  .ai-dock__inner {
    gap: 6px;
  }

  .ai-prompt-bar {
    padding: 6px 7px 6px 12px;
    gap: 6px;
  }

  .ai-prompt-input {
    font-size: 13.5px;
  }

  .ai-send-btn {
    padding: 0 12px;
    font-size: 12.5px;
  }

  .ai-stop-btn {
    padding: 0 10px;
    font-size: 12px;
  }

  .ai-new-chat-btn {
    height: 38px;
    padding: 0 10px;
    font-size: 12px;
  }

  .ai-jump-bottom {
    right: 14px;
    bottom: 82px;
  }
}
</style>
