// Each leaf tumbles at its own depth. Keep the animation off Vue's render path.
export function breeze(frame: HTMLElement, lens: HTMLElement, canvas: HTMLCanvasElement) {
  const ctx = canvas.getContext('2d')
  const leaf = new Path2D('M-1 0 Q-.3 -.6 .36 -.26 L.34 -.12 1 -.2 Q.28 .55 -1 0')
  const leaves = Array.from({ length: 26 }, (_, i) => ({
    x: Math.random(), y: Math.random(), z: (i + 2) / 28, phase: Math.random() * 6.28,
  }))
  let width = 0
  let height = 0
  let top = 0
  const size = new ResizeObserver(() => {
    const rect = frame.getBoundingClientRect()
    width = rect.width
    height = rect.height
    top = rect.top + window.scrollY
    const ratio = Math.min(devicePixelRatio, 1.5)
    canvas.width = width * ratio
    canvas.height = height * ratio
    ctx?.setTransform(ratio, 0, 0, ratio, 0, 0)
  })
  size.observe(frame)

  let x = 0, y = 0, goalX = 0, goalY = 0, gust = 0
  let raf = 0, last = 0, time = 0
  function animate(now: number) {
    raf = requestAnimationFrame(animate)
    const dt = Math.min(0.05, (now - last) / 1000)
    if (dt < 1 / 65 || !width || !height) return
    last = now
    time += dt
    x += (goalX - x) * dt * 5
    y += (goalY - y) * dt * 5
    const scroll = Math.max(0, (window.scrollY - top) / height)
    const dx = x * 1.5 + Math.cos(time * 0.4) * 0.35
    const dy = y * 1.2 + Math.sin(time * 0.5) * 0.35 + scroll * 8
    lens.style.transform = 'translate3d(' + dx + '%, ' + dy + '%, 0) scale(' + (1.04 + scroll * 0.16) + ')'
    if (!ctx) return
    ctx.clearRect(0, 0, width, height)
    gust *= Math.exp(-3 * dt)
    for (const p of leaves) {
      const swing = p.phase + time * (1 + p.z)
      p.x -= dt * (0.022 + p.z * p.z * 0.052 + (goalX - x) * 0.13 + gust * 0.22)
      p.y += dt * (0.025 + p.z * 0.04 + Math.sin(swing) * 0.054)
      if (p.x < -0.05) p.x += 1.1
      if (p.x > 1.05) p.x -= 1.1
      if (p.y > 1.05) p.y -= 1.1
      // Leave the type and download targets clear.
      const visibility = (p.x - 0.40) * 7 + Math.max(0, p.y - 0.52) * 8
      const alpha = width < 700 ? (p.y - 0.42) * 7 : visibility
      if (alpha <= 0) continue
      const r = (2 + 10 * p.z ** 3) * Math.min(1.4, width / 1000 + 0.26)
      ctx.save()
      ctx.translate(p.x * width - x * p.z * 48, p.y * height - y * p.z * 38)
      ctx.rotate(swing * 0.7 + Math.sin(swing))
      ctx.scale(r, r * Math.cos(swing * 1.5))
      ctx.globalAlpha = Math.min(alpha, 1) * (0.45 + 0.5 * p.z)
      ctx.fillStyle = p.z > 0.4 ? '#ea3721' : '#9b1c14'
      ctx.fill(leaf)
      ctx.restore()
    }
  }
  return {
    run(enabled: boolean) {
      if (enabled && !raf) raf = requestAnimationFrame(animate)
      if (!enabled) {
        cancelAnimationFrame(raf)
        raf = 0
      }
    },
    move(event: PointerEvent) {
      const rect = frame.getBoundingClientRect()
      goalX = 0.5 - (event.clientX - rect.left) / rect.width
      goalY = 0.5 - (event.clientY - rect.top) / rect.height
    },
    reset() { goalX = goalY = 0 },
    blow(direction: number) { gust = direction },
    destroy() {
      size.disconnect()
      cancelAnimationFrame(raf)
    },
  }
}
