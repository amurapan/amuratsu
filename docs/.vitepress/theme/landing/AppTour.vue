<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import type { copy } from './content'
import library from '../../../../metadata/en-US/images/phoneScreenshots/1.png'
import manga from '../../../../metadata/en-US/images/phoneScreenshots/3.png'
import novel from '../../../../metadata/en-US/images/phoneScreenshots/4.png'
import player from '../../../../metadata/en-US/images/phoneScreenshots/5.png'

defineProps<{ text: typeof copy.en }>()
const screens = [library, manga, novel, player]
const track = ref<HTMLElement>()
const stage = ref<HTMLElement>()
const active = ref(0)
let frame = 0
let resize: ResizeObserver
let visible: IntersectionObserver

function render() {
  frame = 0
  const rect = track.value!.getBoundingClientRect()
  const height = stage.value!.offsetHeight
  const distance = rect.height - height
  // Only drive the tour when the stage is pinned. The same buttons work without motion.
  if (distance < 1) {
    stage.value!.style.removeProperty('--entrance')
    stage.value!.style.removeProperty('--tilt')
    return
  }
  const progress = Math.min(1, Math.max(0, -rect.top / distance))
  active.value = Math.min(screens.length - 1, Math.floor(progress * screens.length))
  const enter = Math.max(0, Math.min(1, rect.top / height))
  const exit = Math.max(0, Math.min(1, -rect.bottom / height + 1))
  stage.value!.style.setProperty('--entrance', String(enter))
  stage.value!.style.setProperty('--tilt', String(enter * 25 + exit * -20 + 8 - progress * 16))
}
function queue() {
  if (!frame) frame = requestAnimationFrame(render)
}
function choose(index: number) {
  const rect = track.value!.getBoundingClientRect()
  const distance = rect.height - stage.value!.offsetHeight
  active.value = index
  if (distance < 1) return
  window.scrollTo({
    top: window.scrollY + rect.top + distance * (index + 0.5) / screens.length,
    behavior: 'instant',
  })
}
onMounted(() => {
  resize = new ResizeObserver(queue)
  resize.observe(track.value!)
  resize.observe(stage.value!)
  visible = new IntersectionObserver(([entry]) => {
    if (entry.isIntersecting) {
      queue()
      window.addEventListener('scroll', queue, { passive: true })
    } else window.removeEventListener('scroll', queue)
  })
  visible.observe(track.value!)
})
onUnmounted(() => {
  visible.disconnect()
  resize.disconnect()
  window.removeEventListener('scroll', queue)
  cancelAnimationFrame(frame)
})
</script>

<template>
  <section id="features" ref="track" class="track">
    <div ref="stage" class="stage">
      <div class="tour">
        <div class="chapter">
          <h2>{{ text.tour }}<span>.</span></h2>
          <div class="screens">
            <div v-for="([name, description], index) in text.screens" :key="index" class="chapter-row">
              <button :aria-expanded="index === active" :aria-controls="'screen-' + index" @click="choose(index)">
                <span aria-hidden="true">0{{ index + 1 }}</span>{{ name }}
              </button>
              <div :id="'screen-' + index" class="explanation" :aria-hidden="index !== active">
                <p>{{ description }}</p>
              </div>
            </div>
          </div>
        </div>
        <div class="device-view" :class="{ wide: active === 3 }">
          <div class="sun"></div>
          <div class="device">
            <div class="glass">
              <img v-for="(screen, i) in screens" :key="screen" :src="screen"
                :alt="text.screens[i][0]" :aria-hidden="active !== i" :class="{ selected: active === i }"
                draggable="false" loading="lazy" />
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.track {
  background: #191919;
  color: var(--paper);
  border-radius: var(--radius);
  position: relative;
  overflow-anchor: none;
}
.stage { overflow: hidden; display: grid; place-items: center; }
.tour {
  display: grid;
  grid-template-columns: 43% 49%;
  align-items: center;
  justify-content: space-between;
  width: var(--width);
  padding-block: 78px;
}
h2 { margin-bottom: clamp(32px, 6vh, 80px); }
.screens { border-top: 1px solid #484747; }
.chapter-row { border-bottom: 1px solid #484747; }
.chapter-row button {
  display: flex;
  align-items: center;
  gap: 1.1em;
  width: 100%;
  padding-block: clamp(12px, 2.35svh, 28px);
  font-size: clamp(23px, 2.12vw, 38px);
  font-weight: 510;
  letter-spacing: -.04em;
  color: #aba9a6;
  transition: color .35s;
}
.chapter-row button[aria-expanded=true], .chapter-row button:hover { color: white; }
.chapter-row button span {
  font-size: .54em;
  font-variant-numeric: tabular-nums;
  letter-spacing: -.01em;
}
.chapter-row button[aria-expanded=true] span { color: #ff6550; }
.explanation {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transition: grid-template-rows .45s var(--ease), opacity .35s;
}
.explanation[aria-hidden=false] { grid-template-rows: 1fr; opacity: 1; }
.explanation p {
  overflow: hidden;
  color: #d2d0cd;
  max-width: 47ch;
  margin-left: clamp(42px, 3.9vw, 70px);
  letter-spacing: -.01em;
  font-size: clamp(15px, 1.2vw, 20px);
  line-height: 1.55;
  font-weight: 420;
}
.explanation p::after { content: ''; display: block; height: 24px; }
.device-view {
  --size: min(32vw, 610px, 73svh);
  position: relative;
  height: var(--size);
  display: grid;
  place-items: center;
  perspective: 1300px;
}
.sun {
  position: absolute;
  width: min(92%, 68svh);
  aspect-ratio: 1;
  border-radius: 50%;
  background: #e43722;
  transform: scale(calc(1 - var(--entrance, 0) * .85));
}
.device {
  position: relative;
  width: var(--size);
  height: calc(var(--size) * .46);
  transform: rotate(-87deg);
  background: linear-gradient(106deg, #ccc, #434343 27%, #111 56%, #bbb 78%, #464646 85%, #bbb);
  padding: calc(var(--size) * .013);
  border: 1px solid #aaa;
  border-radius: calc(var(--size) * .059);
  box-shadow: inset 0 0 0 2px #0008, -3px 4px 0 #535353, -20px 38px 62px #0b040552;
  transition: transform .95s var(--ease);
}
.device::before, .device::after {
  content: '';
  position: absolute;
  height: 4px;
  width: 9%;
  top: -4px;
  right: 25%;
  border-radius: 4px 4px 0 0;
  background: #777;
}
.device::after { width: 6%; right: 36%; }
.glass {
  overflow: hidden;
  width: 100%;
  height: 100%;
  position: relative;
  border-radius: calc(var(--size) * .046);
  background: #0b0b0b;
  box-shadow: 0 0 0 calc(var(--size) * .008) #0b0b0b;
}
.glass img {
  position: absolute;
  width: calc(var(--size) * .434 - 2px);
  max-width: none;
  height: calc(var(--size) * .974 - 2px);
  left: 50%;
  top: 50%;
  opacity: 0;
  transform: translate(-50%, -50%) rotate(90deg) scale(1.08);
  transition: opacity .48s, transform .7s var(--ease);
}
.glass .selected { opacity: 1; transform: translate(-50%, -50%) rotate(90deg); }
.glass img:last-child { width: 100%; height: 100%; transform: translate(-50%, -50%); }
.wide .device { transform: rotate(0); }
@media (min-width: 821px) {
  .device-view { --size: min(40vw, 780px, max(520px, 76svh)); }
}
@media (max-width: 820px) {
  .tour { grid-template-columns: 1fr; gap: 48px; padding-block: 52px; }
  .device-view { --size: min(82vw, 450px); grid-row: 1; }
  .sun { width: var(--size); }
  .chapter-row button { font-size: 22px; padding: 14px 0; }
  .explanation p { margin-left: 40px; }
}
@media (min-height: 680px) and (prefers-reduced-motion: no-preference) {
  .track { height: 310svh; }
  .stage { position: sticky; top: 0; height: 100svh; }
  .tour { padding: 0; }
  .chapter h2 { font-size: clamp(42px, min(5.4vw, 9svh), 96px); }
  .chapter-row button { font-size: clamp(23px, min(2.12vw, 4svh), 38px); }
  .chapter { transform: translateY(calc(var(--entrance, 0) * 22vh)); }
  .device-view {
    transform: translateY(calc(var(--entrance, 0) * 31vh)) rotate(calc(var(--tilt, 0) * 1deg));
  }
  .device { transform: rotateY(-12deg) rotate(-90deg); }
  .wide .device { transform: rotateY(10deg) rotate(0deg); }
}
@media (max-width: 820px) and (min-height: 680px) and (prefers-reduced-motion: no-preference) {
  .track { height: 270svh; }
  .tour { gap: 4svh; max-width: 520px; }
  .device-view { --size: min(82vw, 40svh, 460px); }
  .sun { width: calc(var(--size) * 1.1); }
  .chapter h2 { font-size: clamp(32px, 4.65svh, 52px); margin-bottom: 2.5svh; }
  .chapter-row button { font-size: clamp(18px, 2.45svh, 26px); padding: 1.25svh 0; min-height: 44px; }
  .explanation p { font-size: clamp(14px, 1.88svh, 18px); line-height: 1.4; margin-left: 0; }
  .explanation p::after { height: 1.65svh; }
}
</style>
