// Both images share the canvas's 2:1 aspect ratio and CSS object-fit crop.
// Wrap the turning page around a cylinder and sample its two visible faces.
const fragment = `
precision highp float;
varying vec2 uv;
uniform sampler2D paper;
uniform sampler2D under;
uniform float progress;
uniform float direction;

void main() {
  vec2 point = vec2(direction > 0.0 ? uv.x : 1.0 - uv.x, uv.y);
  float angle = 0.11 * sin(progress * 3.14159);
  vec2 axis = normalize(vec2(1.0, angle));
  float radius = 0.078;
  vec2 origin = vec2(mix(1.0, -0.36, progress), 0.5);
  float d = dot(point - origin, axis);
  vec2 base = point - d * axis;
  float arc = asin(clamp(d / radius, 0.0, 1.0));
  vec2 front = base + axis * (d < 0.0 ? d : radius * arc);
  vec2 back = base + axis * (radius * (3.14159 - arc) - min(0.0, d));
  if (direction < 0.0) {
    back.x = 1.0 - back.x;
    front.x = 1.0 - front.x;
  }
  vec3 col = texture2D(under, uv).rgb;
  float light = sqrt(max(0.0, 1.0 - pow(max(0.0, d) / radius, 2.0)));
  float shade = 0.38 * exp(-max(0.0, d - radius) * 30.0);
  col *= 1.0 - shade * smoothstep(0.0, 0.06, 1.0 - progress);
  if (d < radius && all(greaterThanEqual(front, vec2(0.0))) && all(lessThanEqual(front, vec2(1.0)))) {
    col = texture2D(paper, front).rgb * (0.6 + light * 0.4);
    float boundary = min(min(back.x, 1.0 - back.x), min(back.y, 1.0 - back.y));
    if (boundary >= 0.0) {
      vec3 fiber = mix(texture2D(paper, back).rgb, vec3(1.0, 0.958, 0.904), 0.76);
      col = fiber * (0.60 + light * 0.40 + sin(arc * 2.0) * 0.08);
    } else {
      col *= 1.0 - 0.3 * exp(boundary * 32.0);
    }
  }
  gl_FragColor = vec4(col, 1.0);
}`

export function createTurn(canvas: HTMLCanvasElement) {
  const gl = canvas.getContext('webgl', { alpha: false, antialias: false, depth: false })
  if (!gl) return

  const program = gl.createProgram()
  if (!program) return
  function attach(type: number, source: string) {
    const shader = gl!.createShader(type)
    if (!shader) return
    gl!.shaderSource(shader, source)
    gl!.compileShader(shader)
    gl!.attachShader(program!, shader)
    gl!.deleteShader(shader)
  }
  attach(gl.VERTEX_SHADER, `
    attribute vec2 position;
    varying vec2 uv;
    void main() {
      uv = vec2(0.5 + position.x * 0.5, 0.5 - position.y * 0.5);
      gl_Position = vec4(position, 0.0, 1.0);
    }`)
  attach(gl.FRAGMENT_SHADER, fragment)
  gl.linkProgram(program)
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
    gl.deleteProgram(program)
    return
  }
  gl.useProgram(program)
  const buffer = gl.createBuffer()
  gl.bindBuffer(gl.ARRAY_BUFFER, buffer)
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW)
  const position = gl.getAttribLocation(program, 'position')
  gl.enableVertexAttribArray(position)
  gl.vertexAttribPointer(position, 2, gl.FLOAT, false, 0, 0)

  const progress = gl.getUniformLocation(program, 'progress')
  const direction = gl.getUniformLocation(program, 'direction')
  const textures = ['paper', 'under'].map((name, index) => {
    const texture = gl.createTexture()
    gl.activeTexture(gl.TEXTURE0 + index)
    gl.bindTexture(gl.TEXTURE_2D, texture)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE)
    gl.uniform1i(gl.getUniformLocation(program, name), index)
    return texture
  })

  return {
    prepare(from: HTMLImageElement, to: HTMLImageElement, step: number) {
      if (gl.isContextLost()) return false
      gl.uniform1f(direction, step)
      for (const [i, image] of [from, to].entries()) {
        gl.activeTexture(gl.TEXTURE0 + i)
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, image)
      }
      return true
    },
    draw(t: number) {
      gl.uniform1f(progress, t)
      gl.drawArrays(gl.TRIANGLES, 0, 3)
    },
    destroy() {
      textures.forEach(texture => gl.deleteTexture(texture))
      gl.deleteBuffer(buffer)
      gl.deleteProgram(program)
    },
  }
}
