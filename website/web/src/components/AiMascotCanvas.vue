<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { MascotMode } from '@/data/types'

const props = withDefaults(
  defineProps<{
    mode?: MascotMode
    theme?: 'light' | 'dark'
    energy?: number
  }>(),
  {
    mode: 'idle',
    theme: 'light',
    energy: undefined,
  },
)

const emit = defineEmits<{
  poke: []
}>()

const wrapRef = ref<HTMLElement | null>(null)
const canvasRef = ref<HTMLCanvasElement | null>(null)

interface SpringState {
  value: number
  target: number
  velocity: number
  stiffness: number
  damping: number
}

function createSpring(initial: number, stiffness: number, damping: number): SpringState {
  return { value: initial, target: initial, velocity: 0, stiffness, damping }
}

function stepSpring(s: SpringState, dt: number): number {
  const force = (s.target - s.value) * s.stiffness
  s.velocity = (s.velocity + force * dt) * Math.exp(-s.damping * dt)
  s.value += s.velocity * dt
  return s.value
}

function clamp(val: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, val))
}

const reducedMotion =
  typeof window !== 'undefined' &&
  Boolean(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches)

const animState = {
  time: 0,
  paused: false,
  pointerClientX: 0,
  pointerClientY: 0,
  pointerInViewport: false,
  lastMouseMoveAt: -999,
  glanceYaw: 0.48,
  glancePitch: -0.36,
  nextGlanceAt: 2.6,
  blinkProgress: 0,
  blinkTimer: 2.2,
  doubleBlinkQueued: false,
  pokeTimer: 0,
  pokeMood: 'happy' as 'happy' | 'surprised',
  energy: 0.12,
}

const springs = {
  yaw: createSpring(0.48, 180, 20),
  pitch: createSpring(-0.36, 180, 20),
  roll: createSpring(0.0, 130, 14),
  scaleX: createSpring(1.0, 220, 12),
  scaleY: createSpring(1.0, 220, 12),
  offsetY: createSpring(0.0, 150, 11),
  leftH: createSpring(1.0, 180, 13),
  rightH: createSpring(1.0, 180, 13),
  leftW: createSpring(1.0, 180, 13),
  rightW: createSpring(1.0, 180, 13),
  smile: createSpring(0.0, 160, 12),
  eyeLift: createSpring(0.0, 140, 12),
  thinkRing: createSpring(0.0, 110, 12),
  listenRing: createSpring(0.0, 110, 12),
}

let rafId = 0
let lastTs = 0
let blinkPhase = 0
let resizeObserver: ResizeObserver | null = null

watch(
  () => props.mode,
  (mode) => {
    if (mode === 'happy') {
      springs.scaleX.velocity += 2.2
      springs.scaleY.velocity -= 2.4
      springs.offsetY.velocity -= 2.6
    } else if (mode === 'curious') {
      springs.scaleX.velocity -= 1.0
      springs.scaleY.velocity += 1.1
    } else if (mode === 'thinking') {
      springs.scaleX.velocity -= 1.2
      springs.scaleY.velocity += 1.3
    }
  },
)

function computePointerAim(): { yaw: number; pitch: number } {
  const canvas = canvasRef.value
  if (!canvas) return { yaw: animState.glanceYaw, pitch: animState.glancePitch }
  const rect = canvas.getBoundingClientRect()
  const cx = rect.left + rect.width * 0.5
  const cy = rect.top + rect.height * 0.46
  const dx = animState.pointerClientX - cx
  const dy = animState.pointerClientY - cy
  const eyeDepth = Math.max(220, Math.min(window.innerWidth, window.innerHeight) * 0.42)
  return {
    yaw: clamp(Math.atan2(dx, eyeDepth), -0.68, 0.68),
    pitch: clamp(Math.atan2(dy, Math.hypot(dx, eyeDepth)), -0.54, 0.54),
  }
}

function rotate3D(x: number, y: number, z: number, yaw: number, pitch: number, roll: number) {
  const cr = Math.cos(roll)
  const sr = Math.sin(roll)
  const x1 = x * cr - y * sr
  const y1 = x * sr + y * cr
  const z1 = z

  // Canvas 2D +Y points DOWN: negative pitch looks UP, positive pitch looks DOWN
  const cp = Math.cos(pitch)
  const sp = Math.sin(pitch)
  const y2 = y1 * cp + z1 * sp
  const z2 = -y1 * sp + z1 * cp
  const x2 = x1

  const cy = Math.cos(yaw)
  const sy = Math.sin(yaw)
  const x3 = x2 * cy + z2 * sy
  const z3 = -x2 * sy + z2 * cy
  const y3 = y2

  return { x: x3, y: y3, z: z3 }
}

function buildCapsuleContour(uCenter: number, vCenter: number, halfW: number, halfH: number): Array<[number, number]> {
  const pts: Array<[number, number]> = []
  const r = Math.min(halfW, halfH)
  const bodyHalfH = Math.max(0.0001, halfH - r)
  const segs = 12

  for (let i = 0; i <= segs; i++) {
    const a = -Math.PI * (i / segs)
    pts.push([uCenter + Math.cos(a) * r, vCenter - bodyHalfH + Math.sin(a) * r])
  }
  for (let i = 0; i <= segs; i++) {
    const a = Math.PI - Math.PI * (i / segs)
    pts.push([uCenter + Math.cos(a) * r, vCenter + bodyHalfH + Math.sin(a) * r])
  }
  return pts
}

function projectSphericalPoints(
  uvPts: Array<[number, number]>,
  yaw: number,
  pitch: number,
  roll: number,
  cx: number,
  cy: number,
  radius: number,
  sx: number,
  sy: number,
) {
  const out: Array<{ x: number; y: number; z: number }> = []
  for (let i = 0; i < uvPts.length; i++) {
    const u = uvPts[i][0]
    const v = uvPts[i][1]
    const cosV = Math.cos(v)
    const x0 = Math.sin(u) * cosV
    const y0 = Math.sin(v)
    const z0 = Math.cos(u) * cosV

    const p = rotate3D(x0, y0, z0, yaw, pitch, roll)
    if (p.z > -0.15) {
      out.push({
        x: cx + p.x * radius * sx,
        y: cy + p.y * radius * sy,
        z: p.z,
      })
    }
  }
  return out
}

function drawCapsuleEye(
  ctx: CanvasRenderingContext2D,
  uCenter: number,
  vCenter: number,
  halfW: number,
  halfH: number,
  yaw: number,
  pitch: number,
  roll: number,
  cx: number,
  cy: number,
  radius: number,
  sx: number,
  sy: number,
  smileAmt: number,
) {
  if (smileAmt > 0.45) {
    const arcPts: Array<[number, number]> = []
    const steps = 16
    const archHeight = halfH * 0.55 * smileAmt
    for (let i = 0; i <= steps; i++) {
      const t = -1 + (2 * i) / steps
      arcPts.push([uCenter + t * (halfW * 1.42), vCenter + (t * t - 0.5) * archHeight])
    }
    const proj = projectSphericalPoints(arcPts, yaw, pitch, roll, cx, cy, radius, sx, sy)
    if (proj.length >= 2) {
      ctx.beginPath()
      ctx.moveTo(proj[0].x, proj[0].y)
      for (let i = 1; i < proj.length; i++) {
        ctx.lineTo(proj[i].x, proj[i].y)
      }
      ctx.strokeStyle = '#ffffff'
      ctx.lineWidth = Math.max(4, radius * 0.115 * (0.75 + 0.25 * Math.min(sx, sy)))
      ctx.lineCap = 'round'
      ctx.lineJoin = 'round'
      ctx.stroke()
    }
    return
  }

  const contour = buildCapsuleContour(uCenter, vCenter, halfW, halfH)
  const proj = projectSphericalPoints(contour, yaw, pitch, roll, cx, cy, radius, sx, sy)
  if (proj.length < 3) return

  ctx.beginPath()
  ctx.moveTo(proj[0].x, proj[0].y)
  for (let i = 1; i < proj.length; i++) {
    ctx.lineTo(proj[i].x, proj[i].y)
  }
  ctx.closePath()
  ctx.fillStyle = '#ffffff'
  ctx.fill()
}

function resizeCanvas() {
  const canvas = canvasRef.value
  if (!canvas) return
  const rect = canvas.getBoundingClientRect()
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  const w = Math.max(1, Math.round(rect.width * dpr))
  const h = Math.max(1, Math.round(rect.height * dpr))
  if (canvas.width !== w || canvas.height !== h) {
    canvas.width = w
    canvas.height = h
  }
}

function sampleEnergy(t: number): number {
  if (typeof props.energy === 'number' && props.mode === 'listening') {
    return clamp(props.energy, 0.12, 1)
  }
  if (props.mode === 'listening') {
    return 0.28 + 0.35 * Math.abs(Math.sin(t * 4.2)) + 0.18 * Math.abs(Math.sin(t * 8.1))
  }
  if (props.mode === 'speaking') {
    return 0.32 + 0.45 * Math.abs(Math.sin(t * 6.5) * Math.cos(t * 2.8))
  }
  return 0.1
}

function updateTargets(dt: number) {
  const t = animState.time
  animState.energy += (sampleEnergy(t) - animState.energy) * Math.min(1, dt * 10)

  if (props.mode !== 'happy' && animState.pokeTimer <= 0) {
    if (blinkPhase > 0) {
      blinkPhase += dt * 7.2
      if (blinkPhase < 1) {
        animState.blinkProgress = blinkPhase
      } else if (blinkPhase < 2) {
        animState.blinkProgress = 2 - blinkPhase
      } else {
        animState.blinkProgress = 0
        blinkPhase = 0
        if (animState.doubleBlinkQueued) {
          animState.doubleBlinkQueued = false
          animState.blinkTimer = 0.14
        } else {
          animState.blinkTimer = 2.4 + Math.random() * 3.2
          animState.doubleBlinkQueued = Math.random() < 0.22
        }
      }
    } else {
      animState.blinkTimer -= dt
      if (animState.blinkTimer <= 0) {
        blinkPhase = 0.001
      }
    }
  } else {
    animState.blinkProgress = 0
    blinkPhase = 0
  }

  if (animState.pokeTimer > 0) {
    animState.pokeTimer = Math.max(0, animState.pokeTimer - dt)
  }

  const pointerActive = animState.pointerInViewport && t - animState.lastMouseMoveAt < 8.0
  const aim = pointerActive ? computePointerAim() : null

  let tYaw = aim ? aim.yaw : animState.glanceYaw
  let tPitch = aim ? aim.pitch : animState.glancePitch
  let tRoll = aim ? clamp(aim.yaw * 0.08, -0.1, 0.1) : animState.glanceYaw * 0.14
  let tScaleX = 1.0
  let tScaleY = 1.0
  let tOffsetY = 0.0
  let tLeftH = 1.0
  let tRightH = 1.0
  let tLeftW = 1.0
  let tRightW = 1.0
  let tSmile = 0.0
  let tEyeLift = 0.0
  let tThinkRing = 0.0
  let tListenRing = 0.0

  if (props.mode === 'idle' && !pointerActive && t >= animState.nextGlanceAt) {
    const poses: Array<[number, number]> = [
      [0.52, -0.38],
      [0.0, -0.04],
      [-0.44, -0.22],
      [0.36, 0.14],
      [0.48, -0.34],
    ]
    const pick = poses[Math.floor(Math.random() * poses.length)]
    animState.glanceYaw = pick[0]
    animState.glancePitch = pick[1]
    animState.nextGlanceAt = t + 2.4 + Math.random() * 2.2
  }

  if (props.mode === 'listening') {
    tYaw = aim ? aim.yaw : 0.06
    tPitch = aim ? aim.pitch : -0.06
    tRoll = Math.sin(t * 2.2) * 0.07
    tLeftH = 1.14 + animState.energy * 0.18
    tRightH = 1.14 + animState.energy * 0.18
    tLeftW = 1.06
    tRightW = 1.06
    tScaleX = 1.0 + animState.energy * 0.06
    tScaleY = 1.0 - animState.energy * 0.04
    tOffsetY = -0.03 * animState.energy
    tListenRing = 1.0
  } else if (props.mode === 'thinking') {
    tYaw = 0.56 + Math.sin(t * 1.9) * 0.14
    tPitch = -0.42 + Math.cos(t * 1.4) * 0.06
    tRoll = 0.16 + Math.sin(t * 1.2) * 0.04
    tLeftH = 0.88
    tRightH = 0.84
    tScaleX = 0.98 + Math.sin(t * 3.0) * 0.015
    tScaleY = 1.02 - Math.sin(t * 3.0) * 0.015
    tThinkRing = 1.0
  } else if (props.mode === 'speaking') {
    const nod = Math.sin(t * 6.4) * animState.energy
    tYaw = aim ? aim.yaw : Math.sin(t * 1.6) * 0.16
    tPitch = aim ? clamp(aim.pitch + nod * 0.08, -0.54, 0.54) : -0.04 + nod * 0.14
    tRoll = Math.sin(t * 2.4) * 0.07
    tScaleX = 1.0 + Math.abs(nod) * 0.05
    tScaleY = 1.0 - Math.abs(nod) * 0.045
    tOffsetY = -Math.abs(nod) * 0.07
    tLeftH = 0.96 + animState.energy * 0.18
    tRightH = 0.96 + animState.energy * 0.18
    tLeftW = 1.05
    tRightW = 1.05
  } else if (props.mode === 'happy') {
    const hop = Math.abs(Math.sin(t * 4.2))
    tYaw = 0.12
    tPitch = -0.14 - hop * 0.08
    tRoll = Math.sin(t * 4.2) * 0.1
    tOffsetY = -hop * 0.16
    tScaleX = 1.06 - hop * 0.09
    tScaleY = 0.94 + hop * 0.11
    tSmile = 1.0
  } else if (props.mode === 'curious') {
    tYaw = 0.22
    tPitch = -0.12
    tRoll = -0.22 + Math.sin(t * 1.8) * 0.03
    tLeftH = 1.18
    tRightH = 0.72
    tLeftW = 1.08
    tRightW = 0.96
    tEyeLift = 1.0
  }

  if (animState.pokeTimer > 0) {
    tSmile = animState.pokeMood === 'happy' ? 1.0 : 0.0
    if (animState.pokeMood === 'surprised') {
      tLeftH = 1.3
      tRightH = 1.3
      tLeftW = 1.12
      tRightW = 1.12
    }
  }

  springs.yaw.target = tYaw
  springs.pitch.target = tPitch
  springs.roll.target = tRoll
  springs.scaleX.target = tScaleX
  springs.scaleY.target = tScaleY
  springs.offsetY.target = tOffsetY
  springs.leftH.target = tLeftH
  springs.rightH.target = tRightH
  springs.leftW.target = tLeftW
  springs.rightW.target = tRightW
  springs.smile.target = tSmile
  springs.eyeLift.target = tEyeLift
  springs.thinkRing.target = tThinkRing
  springs.listenRing.target = tListenRing

  ;(Object.keys(springs) as Array<keyof typeof springs>).forEach((k) => {
    stepSpring(springs[k], dt)
  })
}

function renderMascot() {
  const canvas = canvasRef.value
  if (!canvas) return
  const ctx = canvas.getContext('2d')
  if (!ctx) return

  const w = canvas.width
  const h = canvas.height
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  ctx.clearRect(0, 0, w, h)

  const isDark = props.theme === 'dark'
  const baseRadius = Math.min(w, h) * 0.31
  const cx = w * 0.5
  const baseCy = h * 0.46

  const floatY = reducedMotion ? 0 : Math.sin(animState.time * 2.1) * (baseRadius * 0.045)
  const cy = baseCy + floatY + springs.offsetY.value * baseRadius
  const sx = springs.scaleX.value
  const sy = springs.scaleY.value

  // 1) Listening concentric soundwave rings
  if (springs.listenRing.value > 0.02) {
    const alphaScale = springs.listenRing.value
    for (let i = 0; i < 3; i++) {
      const phase = (animState.time * 0.95 + i * 0.333) % 1
      const ringR = baseRadius * (1.06 + phase * (0.42 + animState.energy * 0.32))
      const ringAlpha = (1 - phase) * alphaScale * (0.28 + animState.energy * 0.32)
      ctx.beginPath()
      ctx.arc(cx, cy, ringR, 0, Math.PI * 2)
      ctx.strokeStyle = isDark
        ? `rgba(96, 165, 250, ${ringAlpha.toFixed(3)})`
        : `rgba(15, 23, 42, ${(ringAlpha * 0.65).toFixed(3)})`
      ctx.lineWidth = (1.6 + (1 - phase) * 1.4) * dpr
      ctx.stroke()
    }
  }

  // 2) Thinking orbiting arc
  if (springs.thinkRing.value > 0.02) {
    const tAlpha = springs.thinkRing.value
    const orbitR = baseRadius * 1.18
    const startAng = animState.time * 2.8
    ctx.save()
    ctx.beginPath()
    ctx.arc(cx, cy, orbitR, startAng, startAng + Math.PI * 0.65)
    ctx.strokeStyle = isDark
      ? `rgba(148, 163, 184, ${(tAlpha * 0.55).toFixed(3)})`
      : `rgba(15, 23, 42, ${(tAlpha * 0.28).toFixed(3)})`
    ctx.lineWidth = 2.2 * dpr
    ctx.lineCap = 'round'
    ctx.stroke()

    const dotAng = startAng + Math.PI * 0.65
    ctx.beginPath()
    ctx.arc(cx + Math.cos(dotAng) * orbitR, cy + Math.sin(dotAng) * orbitR, 3.2 * dpr, 0, Math.PI * 2)
    ctx.fillStyle = isDark
      ? `rgba(96, 165, 250, ${(tAlpha * 0.95).toFixed(3)})`
      : `rgba(37, 99, 235, ${(tAlpha * 0.85).toFixed(3)})`
    ctx.fill()
    ctx.restore()
  }

  // 3) Soft ground shadow
  const liftFactor = Math.max(0.55, 1 - (baseCy - cy) / (baseRadius * 1.6))
  const shadowW = baseRadius * 0.72 * liftFactor * sx
  const shadowH = baseRadius * 0.14 * liftFactor
  const shadowY = baseCy + baseRadius * 1.24
  const shadowGrad = ctx.createRadialGradient(cx, shadowY, 0, cx, shadowY, shadowW)
  if (isDark) {
    shadowGrad.addColorStop(0, 'rgba(0, 0, 0, 0.72)')
    shadowGrad.addColorStop(1, 'rgba(0, 0, 0, 0)')
  } else {
    shadowGrad.addColorStop(0, 'rgba(15, 23, 42, 0.18)')
    shadowGrad.addColorStop(1, 'rgba(15, 23, 42, 0)')
  }
  ctx.save()
  ctx.translate(cx, shadowY)
  ctx.scale(1, shadowH / Math.max(shadowW, 1))
  ctx.beginPath()
  ctx.arc(0, 0, shadowW, 0, Math.PI * 2)
  ctx.fillStyle = shadowGrad
  ctx.fill()
  ctx.restore()

  // 4) Dark mode subtle rim halo
  if (isDark) {
    const haloGrad = ctx.createRadialGradient(cx, cy, baseRadius * 0.84, cx, cy, baseRadius * 1.32)
    haloGrad.addColorStop(0, 'rgba(96, 165, 250, 0.24)')
    haloGrad.addColorStop(0.55, 'rgba(56, 189, 248, 0.08)')
    haloGrad.addColorStop(1, 'rgba(6, 7, 12, 0)')
    ctx.beginPath()
    ctx.arc(cx, cy, baseRadius * 1.32, 0, Math.PI * 2)
    ctx.fillStyle = haloGrad
    ctx.fill()
  }

  // 5) Matte obsidian sphere body
  ctx.save()
  ctx.translate(cx, cy)
  ctx.rotate(springs.roll.value * 0.22)
  ctx.scale(sx, sy)

  const bodyGrad = ctx.createRadialGradient(
    -baseRadius * 0.34,
    -baseRadius * 0.36,
    baseRadius * 0.08,
    0,
    0,
    baseRadius * 1.06,
  )
  if (isDark) {
    bodyGrad.addColorStop(0, '#232735')
    bodyGrad.addColorStop(0.38, '#10121a')
    bodyGrad.addColorStop(0.84, '#05060a')
    bodyGrad.addColorStop(1, '#1a2234')
  } else {
    bodyGrad.addColorStop(0, '#1e2028')
    bodyGrad.addColorStop(0.32, '#0b0c10')
    bodyGrad.addColorStop(1, '#040406')
  }

  ctx.beginPath()
  ctx.arc(0, 0, baseRadius, 0, Math.PI * 2)
  ctx.fillStyle = bodyGrad
  ctx.fill()

  if (isDark) {
    ctx.lineWidth = 1.6 * dpr
    const rimGrad = ctx.createLinearGradient(-baseRadius, -baseRadius, baseRadius, baseRadius)
    rimGrad.addColorStop(0, 'rgba(224, 242, 254, 0.52)')
    rimGrad.addColorStop(0.5, 'rgba(96, 165, 250, 0.22)')
    rimGrad.addColorStop(1, 'rgba(148, 163, 184, 0.35)')
    ctx.strokeStyle = rimGrad
    ctx.stroke()
  }
  ctx.restore()

  // 6) True 3D projected eyes clipped cleanly inside sphere silhouette
  ctx.save()
  ctx.beginPath()
  ctx.ellipse(
    cx,
    cy,
    baseRadius * sx * 0.992,
    baseRadius * sy * 0.992,
    springs.roll.value * 0.22,
    0,
    Math.PI * 2,
  )
  ctx.clip()

  const blinkScale = Math.max(0.08, 1 - animState.blinkProgress * 0.92)
  const baseEyeW = 0.132
  const baseEyeH = 0.285
  const eyeSep = 0.245

  const leftW = baseEyeW * springs.leftW.value
  const rightW = baseEyeW * springs.rightW.value
  const leftH = baseEyeH * springs.leftH.value * blinkScale
  const rightH = baseEyeH * springs.rightH.value * blinkScale

  const lPulse = props.mode === 'thinking' ? Math.sin(animState.time * 5.2) * 0.04 : 0
  const rPulse = props.mode === 'thinking' ? Math.sin(animState.time * 5.2 - 1.1) * 0.04 : 0

  const leftLift = springs.eyeLift.value * 0.06
  const rightLift = -springs.eyeLift.value * 0.045

  drawCapsuleEye(
    ctx,
    -eyeSep,
    leftLift,
    leftW,
    Math.max(0.025, leftH + lPulse),
    springs.yaw.value,
    springs.pitch.value,
    springs.roll.value,
    cx,
    cy,
    baseRadius,
    sx,
    sy,
    springs.smile.value,
  )

  drawCapsuleEye(
    ctx,
    eyeSep,
    rightLift,
    rightW,
    Math.max(0.025, rightH + rPulse),
    springs.yaw.value,
    springs.pitch.value,
    springs.roll.value,
    cx,
    cy,
    baseRadius,
    sx,
    sy,
    springs.smile.value,
  )

  ctx.restore()
}

function tick(ts: number) {
  rafId = requestAnimationFrame(tick)
  if (animState.paused) return
  const dt = lastTs ? Math.min((ts - lastTs) * 0.001, 0.05) : 0.016
  lastTs = ts
  animState.time += reducedMotion ? dt * 0.3 : dt

  resizeCanvas()
  updateTargets(dt)
  renderMascot()
}

function handlePoke() {
  springs.scaleX.velocity += 3.6
  springs.scaleY.velocity -= 3.8
  springs.offsetY.velocity -= 3.2
  animState.pokeMood = Math.random() < 0.7 ? 'happy' : 'surprised'
  animState.pokeTimer = 0.65
  emit('poke')
}

function trackPointer(e: PointerEvent) {
  animState.pointerClientX = e.clientX
  animState.pointerClientY = e.clientY
  animState.pointerInViewport = true
  animState.lastMouseMoveAt = animState.time
}

function handleMouseLeave() {
  animState.pointerInViewport = false
}

function handleVisibilityChange() {
  animState.paused = document.visibilityState === 'hidden'
  if (!animState.paused) lastTs = 0
}

onMounted(() => {
  window.addEventListener('pointermove', trackPointer, { passive: true })
  window.addEventListener('pointerdown', trackPointer, { passive: true })
  document.addEventListener('mouseleave', handleMouseLeave)
  window.addEventListener('blur', handleMouseLeave)
  document.addEventListener('visibilitychange', handleVisibilityChange)

  if (typeof ResizeObserver !== 'undefined' && wrapRef.value) {
    resizeObserver = new ResizeObserver(() => resizeCanvas())
    resizeObserver.observe(wrapRef.value)
  }

  resizeCanvas()
  rafId = requestAnimationFrame(tick)
})

onBeforeUnmount(() => {
  if (rafId) cancelAnimationFrame(rafId)
  resizeObserver?.disconnect()
  window.removeEventListener('pointermove', trackPointer)
  window.removeEventListener('pointerdown', trackPointer)
  document.removeEventListener('mouseleave', handleMouseLeave)
  window.removeEventListener('blur', handleMouseLeave)
  document.removeEventListener('visibilitychange', handleVisibilityChange)
})
</script>

<template>
  <div
    ref="wrapRef"
    class="mascot-canvas-wrap"
    role="button"
    tabindex="0"
    title="移动鼠标让小黑球视线跟随，点击它可戳一戳互动"
    aria-label="鑫链科技 AI 拟人黑球"
    @click="handlePoke"
    @keydown.enter.prevent="handlePoke"
    @keydown.space.prevent="handlePoke"
  >
    <canvas ref="canvasRef" class="mascot-canvas"></canvas>
  </div>
</template>

<style scoped>
.mascot-canvas-wrap {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  user-select: none;
  -webkit-user-select: none;
  outline: none;
}

.mascot-canvas {
  width: 100%;
  height: 100%;
  display: block;
}
</style>
