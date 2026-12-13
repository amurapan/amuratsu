<script setup lang="ts">
const paths = {
  right: 'M4 12h16m-7-7 7 7-7 7',
  left: 'M20 12H4m7-7-7 7 7 7',
  up: 'M12 20V4m-7 7 7-7 7 7',
  down: 'M12 4v16m-7-7 7 7 7-7',
  external: 'M5 19 19 5M6 5h13v13',
  chevron: 'm6 9 6 6 6-6',
  download: 'M12 2v13m-5-5 5 5 5-5M4 15v4a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-4',
  globe: 'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M2 12h20M12 2c-6 5.5-6 14.5 0 20 6-5.5 6-14.5 0-20Z',
  plus: 'M12 4v16m8-8H4',
  menu: 'M3 8.5h18M3 15.5h18',
  close: 'M5 5l14 14M5 19 19 5',
  pause: 'M8 5v14M16 5v14',
  play: 'M6 4v16l13-8Z',
}
defineProps<{ name: keyof typeof paths | 'brand' | 'android' | 'windows' | 'linux' }>()
</script>

<template>
  <svg v-if="name === 'brand'" viewBox="32 28 44 52" aria-hidden="true">
    <path fill="currentColor" fill-rule="evenodd"
      d="M39 29H69Q76 29 76 36V76Q76 80 72 78L54 68 36 78Q32 80 32 76V36Q32 29 39 29ZM48 42Q46 41 46 44V58Q46 61 49 60L63 52Q65 51 63 49Z" />
  </svg>
  <svg v-else-if="name === 'android'" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
    <path fill-rule="evenodd" d="M0 18.5a11.9 11.9 0 0 1 6.4-10L4.3 4.8c-.4-.7.6-1.3 1-.6l2.2 3.8a12.5 12.5 0 0 1 9 0l2.2-3.8c.4-.7 1.4-.1 1 .6l-2.1 3.7a11.9 11.9 0 0 1 6.4 10ZM5.5 13.7a1 1 0 1 0 2 0 1 1 0 0 0-2 0m11 0a1 1 0 1 0 2 0 1 1 0 0 0-2 0" />
  </svg>
  <svg v-else-if="name === 'windows'" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
    <path d="M2 2h9.3v9.3H2zm10.7 0H22v9.3h-9.3zM2 12.7h9.3V22H2zm10.7 0H22V22h-9.3z" />
  </svg>
  <svg v-else-if="name === 'linux'" viewBox="0 0 24 24" aria-hidden="true" fill="none"
    stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" stroke-width="1.5">
    <rect x="1" y="3" width="22" height="18" rx="3" /><path d="m6 8 4 4-4 4m7 0h5" />
  </svg>
  <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7"
    stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path :d="paths[name]" />
  </svg>
</template>
