import {
  WebGLRenderer, Scene, PerspectiveCamera, Mesh, SphereGeometry, PlaneGeometry,
  ShaderMaterial, NormalBlending, Group, SRGBColorSpace,
} from 'three';

export type OrbMode = 'idle' | 'listen' | 'think' | 'done';

export interface Orb {
  setMode(m: OrbMode): void;
  pulse(strength?: number): void;
  destroy(): void;
}

// Logo bar heights, as a fraction of the sphere radius (matches helium-mark.svg)
const LOGO = [0.318, 0.682, 1.0, 0.591, 0.25];
const ENV = [0.5, 0.82, 1.0, 0.86, 0.55];

const sphereVert = /* glsl */ `
uniform float uTime;
uniform float uLevel;
varying vec3 vN;
varying vec3 vV;
void main() {
  vec3 p = position;
  float w = sin(p.y * 5.0 + uTime * 3.1) * 0.6 + sin(p.x * 4.0 - uTime * 2.3) * 0.4;
  p += normal * w * 0.014 * uLevel;
  vec4 mv = modelViewMatrix * vec4(p, 1.0);
  vN = normalize(normalMatrix * normal);
  vV = normalize(-mv.xyz);
  gl_Position = projectionMatrix * mv;
}`;

const sphereFrag = /* glsl */ `
uniform float uLevel;
varying vec3 vN;
varying vec3 vV;
void main() {
  vec3 N = normalize(vN);
  vec3 V = normalize(vV);
  vec3 L = normalize(vec3(-0.55, 0.65, 0.75));
  float d = dot(N, L) * 0.5 + 0.5;
  vec3 deep = vec3(0.027, 0.12, 0.56);
  vec3 mid  = vec3(0.043, 0.196, 0.85);
  vec3 acc  = vec3(0.184, 0.42, 1.0);
  vec3 hi   = vec3(0.357, 0.55, 1.0);
  vec3 soft = vec3(0.62, 0.74, 1.0);
  vec3 col = mix(deep, mid, smoothstep(0.05, 0.4, d));
  col = mix(col, acc, smoothstep(0.35, 0.68, d));
  col = mix(col, hi, smoothstep(0.66, 0.9, d));
  col = mix(col, soft, smoothstep(0.9, 1.0, d) * 0.7);
  float fres = pow(1.0 - max(dot(N, V), 0.0), 2.6);
  // bounce light along the lower-right rim
  float rimSide = smoothstep(-0.1, 0.7, dot(N, normalize(vec3(0.7, -0.6, 0.2))));
  col += vec3(0.56, 0.7, 1.0) * fres * rimSide * 0.55;
  // darken the far upper-left rim a touch for roundness
  col *= 1.0 - fres * 0.25 * (1.0 - rimSide);
  // listening glow from within
  col += acc * uLevel * 0.22 * (1.0 - fres);
  gl_FragColor = vec4(col, 1.0);
}`;

const glassFrag = /* glsl */ `
varying vec3 vN;
varying vec3 vV;
void main() {
  vec3 N = normalize(vN);
  vec3 V = normalize(vV);
  vec3 L = normalize(vec3(-0.55, 0.65, 0.75));
  vec3 H = normalize(L + V);
  float nh = max(dot(N, H), 0.0);
  float spec = pow(nh, 90.0) * 1.1 + pow(nh, 14.0) * 0.22;
  // a second, smaller glint
  vec3 L2 = normalize(vec3(-0.75, 0.35, 0.6));
  float g2 = pow(max(dot(N, normalize(L2 + V)), 0.0), 400.0) * 0.6;
  float a = clamp(spec + g2, 0.0, 1.0);
  gl_FragColor = vec4(vec3(1.0), a);
}`;

const plainVert = /* glsl */ `
varying vec2 vUv;
void main() { vUv = uv; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`;

const barsFrag = /* glsl */ `
uniform float uH[5];
varying vec2 vUv;
float capsule(vec2 p, vec2 c, float hw, float hh) {
  vec2 q = abs(p - c);
  q.y = max(q.y - max(hh - hw, 0.0), 0.0);
  return length(vec2(q.x, q.y)) - hw;
}
void main() {
  vec2 p = (vUv - 0.5) * 2.0; // -1..1, sphere radius = 1
  float dBar = 1e5;
  float dSh = 1e5;
  for (int i = 0; i < 5; i++) {
    float x = (float(i) - 2.0) * 0.236;
    float hh = uH[i] * 0.5;
    dBar = min(dBar, capsule(p, vec2(x, 0.0), 0.0727, max(hh, 0.0727)));
    dSh = min(dSh, capsule(p, vec2(x + 0.012, -0.03), 0.0727, max(hh, 0.0727)));
  }
  float aa = fwidth(dBar) * 1.2;
  float bar = 1.0 - smoothstep(-aa, aa, dBar);
  float sh = (1.0 - smoothstep(-0.02, 0.07, dSh)) * 0.5;
  vec3 white = mix(vec3(0.9, 0.94, 1.0), vec3(1.0), smoothstep(-0.6, 0.6, p.y));
  vec3 shade = vec3(0.02, 0.08, 0.38);
  float a = max(bar, sh);
  vec3 col = mix(shade, white, bar);
  gl_FragColor = vec4(col, a);
}`;

const haloFrag = /* glsl */ `
uniform float uLevel;
uniform float uPulse;
varying vec2 vUv;
void main() {
  vec2 p = (vUv - 0.5) * 2.0 * 2.6; // plane spans 2.6 radii each side
  float r = length(p);
  float glow = exp(-pow(max(r - 0.92, 0.0) * 2.1, 1.35)) * smoothstep(0.7, 1.0, r);
  float strength = 0.34 + uLevel * 0.32 + uPulse * 0.4;
  gl_FragColor = vec4(vec3(0.184, 0.42, 1.0), clamp(glow * strength, 0.0, 1.0));
}`;

export function createOrb(host: HTMLElement, opts: { reducedMotion: boolean }): Orb | null {
  let renderer: WebGLRenderer;
  try {
    renderer = new WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
  } catch {
    return null;
  }
  renderer.outputColorSpace = SRGBColorSpace;
  renderer.setClearColor(0x000000, 0);
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  host.appendChild(renderer.domElement);
  renderer.domElement.setAttribute('aria-hidden', 'true');

  const scene = new Scene();
  const camera = new PerspectiveCamera(28, 1, 0.1, 50);
  camera.position.set(0, 0, 7.2);

  const uniforms = { uTime: { value: 0 }, uLevel: { value: 0 } };
  const sphereGeo = new SphereGeometry(1, 128, 96);
  const sphere = new Mesh(sphereGeo, new ShaderMaterial({ uniforms, vertexShader: sphereVert, fragmentShader: sphereFrag }));

  const glass = new Mesh(sphereGeo, new ShaderMaterial({
    uniforms, vertexShader: sphereVert, fragmentShader: glassFrag,
    transparent: true, depthTest: false, depthWrite: false, blending: NormalBlending,
  }));
  glass.scale.setScalar(1.002);
  glass.renderOrder = 3;

  const barH = { value: LOGO.slice() };
  const bars = new Mesh(new PlaneGeometry(2, 2), new ShaderMaterial({
    uniforms: { uH: barH }, vertexShader: plainVert, fragmentShader: barsFrag,
    transparent: true, depthTest: false, depthWrite: false,
  }));
  bars.position.z = 0.42;
  bars.renderOrder = 2;

  const haloU = { uLevel: uniforms.uLevel, uPulse: { value: 0 } };
  const halo = new Mesh(new PlaneGeometry(5.2, 5.2), new ShaderMaterial({
    uniforms: haloU, vertexShader: plainVert, fragmentShader: haloFrag,
    transparent: true, depthWrite: false, blending: NormalBlending,
  }));
  halo.position.z = -1.2;
  halo.renderOrder = 0;

  const orb = new Group();
  orb.add(sphere, bars, glass);
  const floatG = new Group();
  floatG.add(halo, orb);
  scene.add(floatG);

  // ---- state ----
  let mode: OrbMode = 'idle';
  let modeT = 0;
  let level = 0;
  let pulse = 0;
  let wordKick = 0;
  const heights = LOGO.slice();
  const vel = [0, 0, 0, 0, 0];
  const pointer = { x: 0, y: 0, tx: 0, ty: 0 };

  const onPointer = (e: PointerEvent) => {
    const r = host.getBoundingClientRect();
    const cx = r.left + r.width / 2, cy = r.top + r.height / 2;
    pointer.tx = Math.max(-1, Math.min(1, (e.clientX - cx) / (window.innerWidth * 0.5)));
    pointer.ty = Math.max(-1, Math.min(1, (e.clientY - cy) / (window.innerHeight * 0.5)));
  };
  if (!opts.reducedMotion) window.addEventListener('pointermove', onPointer, { passive: true });

  const resize = () => {
    const w = host.clientWidth || 400, h = host.clientHeight || 400;
    const c = renderer.domElement;
    const cw = c.clientWidth || w, ch = c.clientHeight || h;
    renderer.setSize(cw, ch, false);
    camera.aspect = cw / ch;
    // keep the sphere filling ~ host size within the larger canvas
    const frac = w / cw; // sphere diameter as a fraction of canvas width
    const fovRad = (camera.fov * Math.PI) / 180;
    const visibleH = 2 / (frac * 0.74) / camera.aspect; // world units of canvas height
    camera.position.z = (visibleH / 2) / Math.tan(fovRad / 2);
    camera.updateProjectionMatrix();
  };
  const ro = new ResizeObserver(() => { resize(); if (!running) renderer.render(scene, camera); });
  ro.observe(host);
  resize();

  let running = false;
  let visible = true;
  let raf = 0;
  let last = performance.now();
  let t = 0;

  function step(dt: number) {
    t += dt;
    modeT += dt;
    uniforms.uTime.value = t;

    // target heights by mode
    const target = [0, 0, 0, 0, 0];
    let targetLevel = 0;
    if (mode === 'idle') {
      for (let i = 0; i < 5; i++) target[i] = LOGO[i] * (0.94 + 0.06 * Math.sin(t * 1.6 + i * 0.8));
    } else if (mode === 'listen') {
      const env = 0.45 + 0.3 * Math.abs(Math.sin(t * 4.7) * Math.sin(t * 1.9 + 0.6)) + wordKick * 0.45;
      targetLevel = Math.min(1, env);
      for (let i = 0; i < 5; i++) {
        const jitter = 0.55 + 0.45 * Math.abs(Math.sin(t * (9 + i * 1.3) + i * 1.7));
        target[i] = Math.min(0.96, 0.18 + ENV[i] * env * jitter * 0.95);
      }
    } else if (mode === 'think') {
      targetLevel = 0.25;
      for (let i = 0; i < 5; i++) {
        const s = Math.sin(t * 7 - i * 0.95);
        target[i] = 0.2 + 0.32 * s * s * ENV[i];
      }
    } else {
      for (let i = 0; i < 5; i++) target[i] = LOGO[i];
    }
    wordKick *= Math.pow(0.02, dt);
    pulse *= Math.pow(0.15, dt);
    level += (targetLevel - level) * Math.min(1, dt * 6);
    uniforms.uLevel.value = level;
    haloU.uPulse.value = pulse;

    // springy bars
    const k = mode === 'done' ? 140 : 260, damp = mode === 'done' ? 15 : 2 * Math.sqrt(260);
    for (let i = 0; i < 5; i++) {
      const a = (target[i] - heights[i]) * k - vel[i] * damp;
      vel[i] += a * dt;
      heights[i] += vel[i] * dt;
      barH.value[i] = Math.min(1.02, Math.max(0.146, heights[i]));
    }

    // pointer tilt + float
    pointer.x += (pointer.tx - pointer.x) * Math.min(1, dt * 3);
    pointer.y += (pointer.ty - pointer.y) * Math.min(1, dt * 3);
    orb.rotation.y = pointer.x * 0.42;
    orb.rotation.x = pointer.y * 0.32;
    floatG.position.y = Math.sin(t * 0.9) * 0.06;
    floatG.position.x = pointer.x * 0.06;
    orb.rotation.z = Math.sin(t * 0.55) * 0.035;
    const s = 1 + level * 0.025 + pulse * 0.03;
    orb.scale.setScalar(s);
  }

  function frame(now: number) {
    const dt = Math.min(0.05, (now - last) / 1000);
    last = now;
    step(dt);
    renderer.render(scene, camera);
    raf = requestAnimationFrame(frame);
  }
  function start() {
    if (running || opts.reducedMotion) return;
    running = true;
    last = performance.now();
    raf = requestAnimationFrame(frame);
  }
  function stop() { running = false; cancelAnimationFrame(raf); }

  const io = new IntersectionObserver((entries) => {
    visible = entries[0].isIntersecting;
    if (visible && !document.hidden) start(); else stop();
  });
  io.observe(host);
  const onVis = () => { if (document.hidden) stop(); else if (visible) start(); };
  document.addEventListener('visibilitychange', onVis);

  // first frame
  step(0);
  renderer.render(scene, camera);
  if (opts.reducedMotion) {
    // static logo pose
    renderer.render(scene, camera);
  } else start();

  return {
    setMode(m) {
      mode = m; modeT = 0;
      if (m === 'done') pulse = 1;
      if (opts.reducedMotion) {
        for (let i = 0; i < 5; i++) { heights[i] = m === 'listen' ? 0.2 + ENV[i] * 0.7 : LOGO[i]; barH.value[i] = heights[i]; }
        renderer.render(scene, camera);
      }
    },
    pulse(strength = 1) { wordKick = Math.min(1, wordKick + strength); },
    destroy() {
      stop(); ro.disconnect(); io.disconnect();
      window.removeEventListener('pointermove', onPointer);
      document.removeEventListener('visibilitychange', onVis);
      renderer.dispose(); renderer.domElement.remove();
    },
  };
}
