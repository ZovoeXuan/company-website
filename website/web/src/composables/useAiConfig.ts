import { ref } from 'vue'
import { getPublicAiConfig } from '@/api/ai'
import type { PublicAiConfig } from '@/data/types'

const aiConfig = ref<PublicAiConfig | null>(null)
const aiConfigLoaded = ref(false)
let inFlightPromise: Promise<PublicAiConfig | null> | null = null

export async function loadPublicAiConfig(force = false): Promise<PublicAiConfig | null> {
  if (inFlightPromise && !force) return inFlightPromise
  inFlightPromise = getPublicAiConfig()
    .then((cfg) => {
      aiConfig.value = cfg
      aiConfigLoaded.value = true
      return cfg
    })
    .catch(() => {
      aiConfigLoaded.value = true
      return aiConfig.value
    })
    .finally(() => {
      inFlightPromise = null
    })
  return inFlightPromise
}

export function usePublicAiConfig() {
  return {
    aiConfig,
    aiConfigLoaded,
    loadPublicAiConfig,
  }
}
