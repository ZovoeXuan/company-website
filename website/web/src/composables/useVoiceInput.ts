import { onBeforeUnmount, ref } from 'vue'

interface SpeechRecognitionAlternativeLike {
  transcript: string
}

interface SpeechRecognitionResultLike {
  0: SpeechRecognitionAlternativeLike
  isFinal: boolean
  length: number
}

interface SpeechRecognitionEventLike {
  results: ArrayLike<SpeechRecognitionResultLike>
}

interface SpeechRecognitionInstance {
  lang: string
  interimResults: boolean
  continuous: boolean
  maxAlternatives: number
  onresult: ((e: SpeechRecognitionEventLike) => void) | null
  onerror: ((e: { error?: string }) => void) | null
  onend: (() => void) | null
  start: () => void
  stop: () => void
}

export function useVoiceInput(options: {
  onTranscript?: (text: string, isFinal: boolean) => void
  onNotice?: (message: string) => void
} = {}) {
  const listening = ref(false)
  const voiceEnergy = ref(0.18)

  const SpeechCtor =
    typeof window !== 'undefined'
      ? ((window as any).SpeechRecognition || (window as any).webkitSpeechRecognition)
      : undefined

  const isSupported = Boolean(SpeechCtor)

  let recognition: SpeechRecognitionInstance | null = null
  let micStream: MediaStream | null = null
  let audioCtx: AudioContext | null = null
  let analyser: AnalyserNode | null = null
  let micData: Uint8Array<ArrayBuffer> | null = null
  let energyRaf = 0

  function cleanupAudio() {
    if (energyRaf) {
      cancelAnimationFrame(energyRaf)
      energyRaf = 0
    }
    if (micStream) {
      micStream.getTracks().forEach((track) => track.stop())
      micStream = null
    }
    if (audioCtx) {
      audioCtx.close().catch(() => {})
      audioCtx = null
    }
    analyser = null
    micData = null
    voiceEnergy.value = 0.15
  }

  function pumpEnergy() {
    if (!listening.value) return
    if (analyser && micData) {
      analyser.getByteFrequencyData(micData)
      let sum = 0
      for (let i = 2; i < Math.min(48, micData.length); i++) {
        sum += micData[i]
      }
      const avg = sum / (46 * 255)
      voiceEnergy.value = Math.min(1, Math.max(0.18, avg * 2.8))
    } else {
      const now = performance.now() * 0.001
      voiceEnergy.value = 0.28 + 0.32 * Math.abs(Math.sin(now * 4.5))
    }
    energyRaf = requestAnimationFrame(pumpEnergy)
  }

  async function initOptionalAnalyser() {
    if (typeof navigator === 'undefined' || !navigator.mediaDevices?.getUserMedia) {
      pumpEnergy()
      return
    }
    try {
      micStream = await navigator.mediaDevices.getUserMedia({ audio: true })
      if (!listening.value) {
        cleanupAudio()
        return
      }
      const AC = window.AudioContext || (window as any).webkitAudioContext
      if (AC) {
        audioCtx = new AC()
        const src = audioCtx.createMediaStreamSource(micStream)
        analyser = audioCtx.createAnalyser()
        analyser.fftSize = 256
        micData = new Uint8Array(analyser.frequencyBinCount)
        src.connect(analyser)
      }
    } catch {
      // Gracefully fall back to simulated wave energy
    } finally {
      if (listening.value) pumpEnergy()
    }
  }

  function stop() {
    listening.value = false
    if (recognition) {
      try {
        recognition.onresult = null
        recognition.onerror = null
        recognition.onend = null
        recognition.stop()
      } catch {
        // ignore
      }
      recognition = null
    }
    cleanupAudio()
  }

  function start() {
    if (listening.value) {
      stop()
      return
    }
    if (!SpeechCtor) {
      options.onNotice?.('当前浏览器暂不支持原生语音识别，请直接输入文字提问。')
      return
    }

    try {
      const rec = new SpeechCtor() as SpeechRecognitionInstance
      rec.lang = 'zh-CN'
      rec.interimResults = true
      rec.continuous = false
      rec.maxAlternatives = 1

      rec.onresult = (event: SpeechRecognitionEventLike) => {
        let fullText = ''
        let anyFinal = false
        for (let i = 0; i < event.results.length; i++) {
          const item = event.results[i]
          if (item?.[0]?.transcript) {
            fullText += item[0].transcript
          }
          if (item?.isFinal) anyFinal = true
        }
        const cleaned = fullText.trim()
        if (cleaned) {
          options.onTranscript?.(cleaned, anyFinal)
        }
      }

      rec.onerror = (event: { error?: string }) => {
        if (event?.error === 'not-allowed' || event?.error === 'service-not-allowed') {
          options.onNotice?.('未获得麦克风权限，您可以直接在输入框打字提问。')
        } else if (event?.error && event.error !== 'no-speech' && event.error !== 'aborted') {
          options.onNotice?.('语音识别暂不可用，请使用文字输入提问。')
        }
        stop()
      }

      rec.onend = () => {
        stop()
      }

      recognition = rec
      listening.value = true
      rec.start()
      void initOptionalAnalyser()
    } catch {
      stop()
      options.onNotice?.('语音输入启动失败，请直接输入文字提问。')
    }
  }

  onBeforeUnmount(stop)

  return {
    isSupported,
    listening,
    voiceEnergy,
    start,
    stop,
  }
}
