<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { withBase } from 'vitepress'
import Icon from './Icon.vue'
import { downloads, type copy } from './content'
import { breeze } from './breeze'
import { createMusic } from './sound'

defineProps<{ text: typeof copy.en }>()
const frame = ref<HTMLElement>()
const lens = ref<HTMLElement>()
const wind = ref<HTMLCanvasElement>()
const muted = ref(true)
const hasAudio = ref(false)
const paused = ref(false)
const reduced = ref(false)
let music: ReturnType<typeof createMusic> | undefined
let motion: ReturnType<typeof breeze> | undefined
let observer: IntersectionObserver
let preference: MediaQueryList
let visible = false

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
  motion?.destroy()
  music?.destroy()
})

function stirLeaves(event: PointerEvent) {
  if ((event.target as HTMLElement).closest('button,a') || event.button !== 0) return
  motion?.move(event)
  motion?.blow(0.6)
}
</script>

<template>
  <div ref="frame" class="cover"
    @pointermove="motion?.move($event)" @pointerleave="motion?.reset()" @pointerdown="stirLeaves">
    <div class="paper">
      <img ref="lens" class="lens" :src="withBase('/landing/islands.webp')" :alt="text.artwork"
        fetchpriority="high" draggable="false" />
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
