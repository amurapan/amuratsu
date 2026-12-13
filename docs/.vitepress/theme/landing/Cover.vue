<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { withBase } from 'vitepress'
import Icon from './Icon.vue'
import { downloads, type copy } from './content'
import { createTurn } from './pageTurn'
import { breeze } from './breeze'
import { createMusic } from './sound'

defineProps<{ text: typeof copy.en }>()
const scenes = ['valley', 'falls', 'islands']
const frame = ref<HTMLElement>()
const lens = ref<HTMLElement>()
const fold = ref<HTMLCanvasElement>()
const wind = ref<HTMLCanvasElement>()
const current = ref(0)
const muted = ref(true)
const hasAudio = ref(false)
const paused = ref(false)
const reduced = ref(false)
let music: ReturnType<typeof createMusic> | undefined
let motion: ReturnType<typeof breeze> | undefined
let renderer: ReturnType<typeof createTurn>
let observer: IntersectionObserver
let preference: MediaQueryList
let visible = false
let busy = false
let animation = 0
let drag: { x: number, y: number } | undefined

function syncMotion() {
  reduced.value = preference.matches
  motion?.run(!paused.value && !reduced.value && visible && !document.hidden)
}
function toggleAudio() {
  music ??= createMusic()
  muted.value = !muted.value
  music.setPlaying(!muted.value)
}
function visibility() {
  syncMotion()
  music?.setPlaying(!muted.value && !document.hidden)
}
watch(paused, syncMotion)
onMounted(() => {
  preference = matchMedia('(prefers-reduced-motion: reduce)')
  preference.addEventListener('change', syncMotion)
  document.addEventListener('visibilitychange', visibility)
  hasAudio.value = !!window.AudioContext
  motion = breeze(frame.value!, lens.value!, wind.value!)
  observer = new IntersectionObserver(([entry]) => {
    visible = entry.isIntersecting
    syncMotion()
  })
  observer.observe(frame.value!)
  syncMotion()
})
onUnmounted(() => {
  observer.disconnect()
  document.removeEventListener('visibilitychange', visibility)
  preference.removeEventListener('change', syncMotion)
  cancelAnimationFrame(animation)
  renderer?.destroy()
  motion?.destroy()
  music?.destroy()
})

async function turn(step: number) {
  if (busy) return
  busy = true
  const target = (current.value + step + scenes.length) % scenes.length
  const images = lens.value!.querySelectorAll('img')
  const from = images[current.value]
  const next = images[target]
  try {
    await next.decode()
  } catch {
    busy = false
    return
  }
  const canvas = fold.value
  if (!canvas) return
  if (paused.value || reduced.value || !from.naturalWidth) {
    current.value = target
    busy = false
    return
  }

  renderer ??= createTurn(canvas)
  const curl = renderer?.prepare(from, next, step)
  motion?.blow(step)
  const start = performance.now()
  function paint(now: number) {
    const t = Math.min(1, Math.max(0, (now - start) / 920))
    const progress = t * t * (3 - 2 * t)
    if (t === 1 || reduced.value || paused.value || !visible) {
      current.value = target
      canvas!.style.visibility = 'hidden'
      next.style.removeProperty('opacity')
      busy = false
      return
    }
    if (curl) {
      renderer!.draw(progress)
      canvas!.style.visibility = 'visible'
    } else {
      next.style.opacity = String(progress)
    }
    animation = requestAnimationFrame(paint)
  }
  animation = requestAnimationFrame(paint)
}

function startDrag(event: PointerEvent) {
  if ((event.target as HTMLElement).closest('button,a') || event.button !== 0) return
  drag = { x: event.clientX, y: event.clientY }
  frame.value!.setPointerCapture(event.pointerId)
  motion?.move(event)
  motion?.blow(0.6)
}
function endDrag(event: PointerEvent) {
  if (!drag) return
  const dx = event.clientX - drag.x
  if (Math.abs(dx) > Math.max(42, Math.abs(event.clientY - drag.y))) turn(dx < 0 ? 1 : -1)
  drag = undefined
}
</script>

<template>
  <div ref="frame" class="cover" role="region" :aria-label="text.gallery"
    @keydown.left.prevent="turn(-1)" @keydown.right.prevent="turn(1)"
    @pointermove="motion?.move($event)" @pointerleave="motion?.reset()" @pointerdown="startDrag"
    @pointerup="endDrag" @pointercancel="drag = undefined">
    <div class="paper">
      <div ref="lens" class="lens">
        <img v-for="(scene, i) in scenes" :key="scene" :src="withBase('/landing/' + scene + '.webp')"
          :alt="text.artwork[i]" :class="{ shown: i === current }" :aria-hidden="i !== current"
          :fetchpriority="i === 0 ? 'high' : 'low'" draggable="false" />
        <canvas ref="fold" width="1774" height="887" aria-hidden="true"></canvas>
      </div>
    </div>
    <canvas ref="wind" class="petals" aria-hidden="true"></canvas>
    <div class="pitch">
      <h1>Amuratsu<span>.</span></h1>
      <p>{{ text.line1 }}<br />{{ text.line2 }}</p>
      <div class="start">
        <a class="pill" :href="downloads.apk"><Icon name="android" />{{ text.get }}</a>
        <a class="text-link" href="#downloads">{{ text.platforms }}<Icon name="external" /></a>
      </div>
    </div>
    <div class="controls">
      <button class="round" :aria-label="text.prev" @click="turn(-1)"><Icon name="left" /></button>
      <button class="round" :aria-label="text.next" @click="turn(1)"><Icon name="right" /></button>
      <div class="counter" aria-live="polite" aria-atomic="true">
        0{{ current + 1 }}<i :style="{ '--part': (current + 1) / scenes.length }"></i>0{{ scenes.length }}
        <span class="sr-only">{{ text.artwork[current] }}</span>
      </div>
      <button v-if="hasAudio" class="sound" :aria-pressed="!muted" @click="toggleAudio">
        <span class="wave" aria-hidden="true"><i v-for="n in 5" :key="n"></i></span>
        {{ muted ? text.soundOff : text.soundOn }}
      </button>
      <button v-if="!reduced" class="motion" :aria-label="paused ? text.play : text.pause" @click="paused = !paused">
        <Icon :name="paused ? 'play' : 'pause'" />
      </button>
    </div>
  </div>
</template>

<style scoped src="./cover.css"></style>
