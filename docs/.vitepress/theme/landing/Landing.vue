<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { withBase } from 'vitepress'
import Icon from './Icon.vue'
import Cover from './Cover.vue'
import AppTour from './AppTour.vue'
import { android, copy, desktop, downloads, project, releases, type Language } from './content'
import './landing.css'

const language = ref<Language>('en')
const t = computed(() => copy[language.value])
const menu = ref(false)
const languageMenu = ref(false)
const header = ref<HTMLElement>()
const languageButton = ref<HTMLButtonElement>()
const menuButton = ref<HTMLButtonElement>()

async function toggleMenu() {
  languageMenu.value = false
  menu.value = !menu.value
  if (menu.value) {
    await nextTick()
    header.value?.querySelector<HTMLAnchorElement>('nav a')?.focus({ preventScroll: true })
  }
}

function chooseLanguage(next: Language) {
  language.value = next
  languageMenu.value = false
  languageButton.value?.focus()
  try { localStorage.setItem('amuratsu-locale', next) } catch { /* Private browsing */ }
}

function closeMenus() {
  if (languageMenu.value) languageButton.value?.focus()
  else if (menu.value) menuButton.value?.focus()
  menu.value = languageMenu.value = false
}

function dismiss(event: Event) {
  if (!header.value?.contains(event.target as Node)) menu.value = languageMenu.value = false
}

onMounted(() => {
  try {
    const saved = localStorage.getItem('amuratsu-locale')
    if (saved === 'ru' || (!saved && navigator.language.startsWith('ru'))) language.value = 'ru'
  } catch { /* The English page also works with storage disabled. */ }

  document.addEventListener('pointerdown', dismiss)
  document.addEventListener('focusin', dismiss)
})

onUnmounted(() => {
  document.removeEventListener('pointerdown', dismiss)
  document.removeEventListener('focusin', dismiss)
})
</script>

<template>
  <div class="amuratsu vp-raw" :lang="language">
    <header ref="header" class="masthead" @keydown.esc="closeMenus">
      <div class="topbar">
        <a class="brand" href="#overview" @click="closeMenus"><Icon name="brand" />Amuratsu</a>
        <nav id="main-links" :class="{ open: menu }" @click="closeMenus">
          <a href="#overview" aria-current="page">{{ t.overview }}</a>
          <a href="#features">{{ t.features }}</a>
          <a href="#downloads" class="mobile-download">{{ t.download }}</a>
          <a href="#faq">{{ t.faq }}</a>
          <a :href="project" target="_blank" rel="noopener">GitHub <Icon name="external" /></a>
        </nav>
        <div class="actions">
          <div class="locale">
            <button ref="languageButton" type="button" :aria-label="t.language + ' ' + language.toUpperCase()"
              :aria-expanded="languageMenu"
              aria-controls="languages" @click="menu = false; languageMenu = !languageMenu">
              <Icon name="globe" />{{ language.toUpperCase() }}<Icon name="chevron" />
            </button>
            <div v-if="languageMenu" id="languages">
              <button lang="en" :aria-pressed="language === 'en'" @click="chooseLanguage('en')">English</button>
              <button lang="ru" :aria-pressed="language === 'ru'" @click="chooseLanguage('ru')">Русский</button>
            </div>
          </div>
          <a class="pill" href="#downloads" @click="closeMenus">{{ t.download }}<Icon name="down" /></a>
          <button ref="menuButton" class="mobile-menu" type="button" :aria-label="menu ? t.close : t.open"
            :aria-expanded="menu" aria-controls="main-links" @click="toggleMenu">
            <Icon :name="menu ? 'close' : 'menu'" />
          </button>
        </div>
      </div>
    </header>
    <main>
      <section id="overview" class="opening">
        <Cover :text="t" />
        <div class="lead-out">
          <a href="#features">{{ t.scroll }}<Icon name="down" /></a>
        </div>
      </section>
      <AppTour :text="t" />
      <section id="downloads" class="download-block">
        <div class="section-heading">
          <h2>{{ t.downloadTitle }}<span>.</span></h2>
          <a class="text-link" :href="releases">{{ t.versions }}<Icon name="external" /></a>
        </div>
        <div class="platform">
          <h3><Icon name="android" />Android <small>8.0+</small></h3>
          <a class="version" :href="releases + '/tag/v' + android">v{{ android }}</a>
          <div class="packages">
            <a :href="downloads.fdroid" class="text-link">F-Droid <Icon name="external" /></a>
            <a :href="downloads.universal" class="text-link">{{ t.universal }} <Icon name="download" /></a>
            <a :href="downloads.apk" class="pill">{{ t.most }} <Icon name="download" /></a>
          </div>
        </div>
        <div class="platform">
          <h3><Icon name="windows" />Windows <small>x64</small></h3>
          <a class="version" :href="releases + '/tag/v' + desktop">v{{ desktop }}</a>
          <div class="packages">
            <a :href="downloads.zip" class="text-link">{{ t.portable }} <Icon name="download" /></a>
            <a :href="downloads.msi" class="pill">{{ t.win }} <Icon name="download" /></a>
          </div>
        </div>
        <div class="platform">
          <h3><Icon name="linux" />Linux <small>x64</small></h3>
          <a class="version" :href="releases + '/tag/v' + desktop">v{{ desktop }}</a>
          <div class="packages">
            <a :href="downloads.deb" class="pill">{{ t.linux }} <Icon name="download" /></a>
          </div>
        </div>
      </section>
      <section id="faq" class="faq-block">
        <h2>{{ t.help }}<span>?</span></h2>
        <div>
          <details v-for="([question, answer], index) in t.answers" :key="index" name="answers">
            <summary>{{ question }}<Icon name="plus" /></summary>
            <p>{{ answer }}</p>
          </details>
        </div>
      </section>
    </main>
    <footer>
      <div class="footer-main">
        <a href="#overview" class="brand"><Icon name="brand" />Amuratsu</a>
        <a class="text-link" :href="withBase('/local-import')">{{ t.files }}</a>
        <a class="text-link" :href="withBase('/source-integrations')">{{ t.sources }}</a>
        <a class="text-link" :href="withBase('/development')">{{ t.development }}</a>
        <a class="text-link" :href="project + '/issues'">{{ t.issues }}</a>
        <a class="text-link" :href="project + '/blob/main/SUPPORT.md'">{{ t.support }}</a>
        <a class="to-top" href="#overview" :aria-label="t.top"><Icon name="up" /></a>
      </div>
      <div class="credits">
        <span>{{ t.based }} <a href="https://github.com/Kototoro-app/Kototoro">Kototoro</a> ·
          <a href="https://github.com/KotatsuApp/Kotatsu">Kotatsu</a></span>
        <a :href="project + '/blob/main/LICENSE'">Apache 2.0</a>
      </div>
    </footer>
  </div>
</template>
