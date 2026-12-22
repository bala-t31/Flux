// Every byte is a point of light. One swarm, drawn in a single WebGL call, that takes a new shape for each part of the story.
// A shape is two lists of four numbers per light: where it is and how big, then its colour and its number in the shape.
const VS = `#version 300 es
precision highp float;
layout(location=0) in vec4 aP; layout(location=1) in vec4 aC; layout(location=2) in vec4 bP; layout(location=3) in vec4 bC; layout(location=4) in vec4 aS;
uniform float uT, uMix, uH, uAsp, uSel, uGrow; uniform ivec2 uMode; uniform vec2 uNet, uShift, uPush; uniform vec4 uRotA, uRotB, uOffA, uOffB;
out vec4 vC;
vec3 turn(vec3 p, vec4 r){ float c = cos(r.y), s = sin(r.y); p.xz = mat2(c, -s, s, c) * p.xz; c = cos(r.x); s = sin(r.x); p.yz = mat2(c, s, -s, c) * p.yz; return p; }
// What each kind of shape does while it rests. m: 0 dust and rings, 1 arrows, 2 apps, 3 years, 4 calendar, 5 streams
vec4 rest(vec4 p, vec4 col, int m, float big, out float l){
  l = 1.; vec3 q = p.xyz; float n = col.a;
  if (m == 1 && n != 0.) { float w = fract((q.y * sign(n)) * .16 - uT * .42 + abs(n) * .12); l = .42 + 1.5 * pow(w, 5.); q.z += sin(uT * .8 + q.y) * .06; }
  if (m == 2 && n >= 0.) { l = uSel < 0. ? 1. : abs(n - uSel) < .5 ? 1.7 : .34; q.y += sin(uT * .7 + n * 1.9) * .1; }
  if (m == 3) { float on = smoothstep(0., .02, uGrow - n); l = mix(.05, 1., on) + 2.2 * on * smoothstep(.02, 0., uGrow - n); }
  if (m == 4 && uSel >= 0.) l = abs(n - uSel) < .5 ? 2.6 : .5;
  if (m == 5) { float side = sign(n), k = side < 0. ? uNet.x : uNet.y, span = uAsp * 6.4 / big; float x = mod(q.x * span + uT * (1.5 + aS.x * 2.1) * (.4 + .6 * k), span * 2.) - span;
    float open = smoothstep(-span * .75, span * .3, x), a = x * .62 + uT * .5; q = vec3(x, side * mix(.42 * sin(a * 2.), 1.75 + .3 * sin(a + side), open) + q.y * (.7 + .5 * open), q.z + side * .5 * cos(a * 2.) * (1. - open)); l = mix(.07, 1., k); }
  return vec4(q, p.w);
}
void main(){
  float la, lb; vec4 a = rest(aP, aC, uMode.x, uOffA.w, la), b = rest(bP, bC, uMode.y, uOffB.w, lb);
  float m = clamp(uMix * 1.5 - aS.y * .5, 0., 1.); m = m * m * (3. - 2. * m); float air = sin(m * 3.14159);
  vec3 p = mix(turn(a.xyz, uRotA) * uOffA.w + uOffA.xyz, turn(b.xyz, uRotB) * uOffB.w + uOffB.xyz, m);
  vec3 w = aS.xyz * 6.283; p += air * (1.1 * vec3(sin(p.y * .7 + w.x + uT * .3), cos(p.x * .6 + w.y), sin(p.x * .5 + w.z)) + vec3(0., 0., 1.6 * (aS.z - .3)));
  p.xy += .012 * vec2(sin(uT * 1.3 + w.x), cos(uT * 1.1 + w.y)); p = turn(p, vec4(uShift.y, uShift.x, 0., 0.));
  float d = 14. - p.z; gl_Position = vec4(p.x * 2.8 / uAsp, p.y * 2.8, 0., d);
  // The pointer parts the lights a little
  vec2 s = gl_Position.xy / d, v = (s - uPush) * vec2(uAsp, 1.); float r = length(v); gl_Position.xy += normalize(v + 1e-4) / vec2(uAsp, 1.) * .05 * exp(-r * r * 60.) * d;
  if (d < 1.) gl_Position = vec4(9., 9., 9., 1.);
  float size = mix(a.w, b.w, m) * uH * 1.4 / d; gl_PointSize = max(size, 1.6); float dim = min(1., size / 1.6); dim *= dim;
  vC = vec4(mix(aC.rgb, bC.rgb, m), mix(la, lb, m) * (1. + air * .25) * dim * (.8 + .2 * sin(uT * 2. + w.z)));
}`;
const FS = `#version 300 es
precision mediump float; in vec4 vC; out vec4 o;
void main(){ float r = length(gl_PointCoord - .5) * 2.; float a = smoothstep(1., .0, r); a = a * a * .75 + smoothstep(.5, .2, r) * .55; o = vec4(vC.rgb * a * vC.a + vec3(.35) * max(0., vC.a - .9) * smoothstep(.45, .1, r), 1.); }`;

export function createField(canvas, count) {
  const gl = canvas.getContext('webgl2', { antialias: false, alpha: false, powerPreference: 'high-performance' }); if (!gl) throw new Error('no webgl2');
  const P = gl.createProgram(); for (const [t, s] of [[gl.VERTEX_SHADER, VS], [gl.FRAGMENT_SHADER, FS]]) { const x = gl.createShader(t); gl.shaderSource(x, s); gl.compileShader(x); if (!gl.getShaderParameter(x, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(x)); gl.attachShader(P, x); }
  gl.linkProgram(P); gl.useProgram(P); const u = new Proxy({}, { get: (o, n) => o[n] ??= gl.getUniformLocation(P, n) });
  const buffer = data => { const b = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW); return b; };
  const seed = buffer(Float32Array.from({ length: count * 4 }, Math.random)); gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE); gl.clearColor(0, 0, 0, 1);
  for (let i = 0; i < 5; i++) gl.enableVertexAttribArray(i); gl.bindBuffer(gl.ARRAY_BUFFER, seed); gl.vertexAttribPointer(4, 4, gl.FLOAT, false, 0, 0);
  let shapes = [], bound = ''; let W = 1, H = 1;
  return {
    gl, count,
    /** Each shape: { mode, data (8 numbers per light), rot [x, y], off [x, y, z, scale] } */
    set(list) { for (const s of shapes) gl.deleteBuffer(s.buf); shapes = list.map(s => ({ ...s, buf: buffer(s.data) })); bound = ''; },
    shapes: () => shapes,
    size(w, h, ratio) { canvas.width = W = Math.round(w * ratio); canvas.height = H = Math.round(h * ratio); gl.viewport(0, 0, W, H); },
    draw(at, o) {
      const i = Math.min(shapes.length - 1, Math.floor(at)), j = Math.min(shapes.length - 1, i + 1), A = shapes[i], B = shapes[j];
      if (bound !== i + ',' + j) { bound = i + ',' + j; [[A, 0], [B, 2]].forEach(([s, n]) => { gl.bindBuffer(gl.ARRAY_BUFFER, s.buf); gl.vertexAttribPointer(n, 4, gl.FLOAT, false, 32, 0); gl.vertexAttribPointer(n + 1, 4, gl.FLOAT, false, 32, 16); }); }
      gl.uniform1f(u.uT, o.t); gl.uniform1f(u.uMix, at - i); gl.uniform1f(u.uH, H); gl.uniform1f(u.uAsp, W / H); gl.uniform1f(u.uSel, o.sel); gl.uniform1f(u.uGrow, o.grow); gl.uniform2i(u.uMode, A.mode, B.mode);
      gl.uniform2f(u.uNet, ...o.net); gl.uniform2f(u.uShift, ...o.shift); gl.uniform2f(u.uPush, ...o.push);
      const spin = s => [s.rot[0], s.rot[1] + (s.spin || 0) * o.t + (s.sway || 0) * Math.sin(o.t * .35), 0, 0]; gl.uniform4f(u.uRotA, ...spin(A)); gl.uniform4f(u.uRotB, ...spin(B)); gl.uniform4f(u.uOffA, ...A.off); gl.uniform4f(u.uOffB, ...B.off);
      gl.clear(gl.COLOR_BUFFER_BIT); gl.drawArrays(gl.POINTS, 0, count);
    },
    /** Where a point of a resting shape lands on the page, in pixels. */
    place(s, [x, y, z], shift, w, h) {
      const turn = (p, a, b) => { let [X, Y, Z] = p, c = Math.cos(b), n = Math.sin(b);[X, Z] = [c * X + n * Z, -n * X + c * Z]; c = Math.cos(a); n = Math.sin(a);[Y, Z] = [c * Y - n * Z, n * Y + c * Z]; return [X, Y, Z]; };
      let p = turn([x, y, z], s.rot[0], s.rot[1]).map((v, i) => v * s.off[3] + s.off[i]); p = turn(p, shift[1], shift[0]); const d = 14 - p[2]; return [(p[0] * 2.8 * h / w / d * .5 + .5) * w, (.5 - p[1] * 2.8 / d * .5) * h, h * 1.4 / d];
    },
  };
}
