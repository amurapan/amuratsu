// A quiet loop of plucked tones, generated only after the sound control is pressed.
export function createMusic() {
  const audio = new AudioContext()
  const volume = audio.createGain()
  volume.gain.value = 0
  volume.connect(audio.destination)
  const echo = audio.createDelay()
  const feedback = audio.createGain()
  echo.delayTime.value = 0.65
  feedback.gain.value = 0.34
  echo.connect(feedback).connect(echo)
  feedback.connect(volume)
  const chords = [
    [50, 57, 64, 66, 69, 76], [47, 54, 62, 66, 73, 69],
    [43, 50, 59, 62, 69, 73], [45, 52, 62, 64, 69, 66],
  ]
  let index = 0
  function phrase() {
    const start = audio.currentTime
    for (const [i, note] of chords[index].entries()) {
      const at = start + [0, 0.06, 0.8, 1.6, 3.2, 3.6][i]
      const tone = audio.createOscillator()
      const envelope = audio.createGain()
      tone.frequency.value = 440 * 2 ** ((note - 69) / 12)
      envelope.gain.setValueAtTime(0, at)
      envelope.gain.linearRampToValueAtTime(i < 2 ? 0.07 : 0.04, at + (i < 2 ? 0.6 : 0.02))
      envelope.gain.exponentialRampToValueAtTime(0.0001, at + 5)
      tone.connect(envelope).connect(volume)
      envelope.connect(echo)
      tone.start(at)
      tone.stop(at + 5)
    }
    index = (index + 1) % chords.length
  }
  let timer = 0, suspend = 0
  return {
    setPlaying(enabled: boolean) {
      clearTimeout(suspend)
      if (enabled) {
        void audio.resume()
        if (!timer) {
          phrase()
          timer = window.setInterval(phrase, 5600)
        }
      } else {
        clearInterval(timer)
        timer = 0
        suspend = window.setTimeout(() => audio.suspend(), 350)
      }
      volume.gain.setTargetAtTime(enabled ? 1 : 0, audio.currentTime, 0.06)
    },
    destroy() {
      clearTimeout(suspend)
      clearInterval(timer)
      void audio.close()
    },
  }
}
