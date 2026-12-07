/* eslint-disable security/detect-object-injection */
import { useEffect, useRef } from 'react';
import * as THREE from 'three';
import { mergeGeometries } from 'three/examples/jsm/utils/BufferGeometryUtils.js';
import './StringLights.css';

export interface StringLightsProps {
  colors?: string[];
  count?: number;
  shape?: 'c9' | 'globe';
  bulbSize?: number;
  sag?: number;
  depth?: number;
  swing?: number;
  brightness?: number;
  glow?: number;
  twinkle?: boolean;
  wireColor?: string;
  intro?: boolean;
  theme?: 'dark' | 'light';
  className?: string;
}

const MAX_BULBS = 48;
const NODES_PER_BULB = 2;
const ITERATIONS = 48;
const STEP = 1 / 120;
const RING = 8;
const GRAVITY = -900;
const TILT = Math.cos(1.1);

const hash = (n: number) => {
  const s = Math.sin(n * 12.9898 + 78.233) * 43758.5453;
  return s - Math.floor(s);
};

const smooth = (a: number, b: number, x: number) => {
  const t = Math.min(1, Math.max(0, (x - a) / (b - a)));
  return t * t * (3 - 2 * t);
};

const FULLSCREEN_VERT = /* glsl */ `
varying vec2 vUv;
void main() {
  vUv = position.xy * 0.5 + 0.5;
  gl_Position = vec4(position.xy, 0.0, 1.0);
}
`;

const LIGHTS_PARS = /* glsl */ `
uniform int uCount;
uniform vec3 uLightPos[${MAX_BULBS}];
uniform vec3 uLightCol[${MAX_BULBS}];
uniform float uFalloff;
uniform float uKey;
uniform float uAmbient;
uniform float uSpec;
uniform vec3 uBase;
uniform vec3 uEnvTop;
uniform vec3 uEnvBottom;
varying vec3 vW;
varying vec3 vN;

vec3 shadePlastic(vec3 base) {
  vec3 N = normalize(vN);
  if (!gl_FrontFacing) N = -N;
  vec3 V = normalize(cameraPosition - vW);
  vec3 K = normalize(vec3(-0.45, 0.8, 0.55));
  float ndv = max(dot(N, V), 0.0);
  vec3 env = mix(uEnvBottom, uEnvTop, N.y * 0.5 + 0.5);
  vec3 col = base * env * uAmbient;
  float kd = max(dot(N, K), 0.0);
  col += base * uKey * (0.35 + 0.65 * kd);
  vec3 H = normalize(K + V);
  col += vec3(uKey) * (pow(max(dot(N, H), 0.0), 60.0) * 1.6 + pow(max(dot(N, H), 0.0), 8.0) * 0.06) * uSpec;
  float fres = 0.04 + 0.96 * pow(1.0 - ndv, 5.0);
  col += env * fres * uSpec * 0.6;
  for (int i = 0; i < ${MAX_BULBS}; i++) {
    if (i >= uCount) break;
    vec3 L = uLightPos[i] - vW;
    float d2 = dot(L, L);
    L *= inversesqrt(d2);
    vec3 E = uLightCol[i] / (1.0 + d2 * uFalloff);
    float nl = dot(N, L);
    float diff = max(nl, 0.0) * 0.8 + max(nl + 0.4, 0.0) * 0.14;
    float sp = pow(max(dot(N, normalize(L + V)), 0.0), 48.0);
    col += E * (base * diff + sp * uSpec * 1.8);
  }
  return col;
}
`;

const PLASTIC_VERT = /* glsl */ `
varying vec3 vW;
varying vec3 vN;
void main() {
  mat4 m = modelMatrix;
  #ifdef USE_INSTANCING
  m = m * instanceMatrix;
  #endif
  vec4 w = m * vec4(position, 1.0);
  vW = w.xyz;
  vN = normalize(mat3(m) * normal);
  gl_Position = projectionMatrix * viewMatrix * w;
}
`;

const PLASTIC_FRAG = /* glsl */ `
${LIGHTS_PARS}
void main() {
  gl_FragColor = vec4(shadePlastic(uBase), 1.0);
}
`;

const BULB_VERT = /* glsl */ `
uniform vec3 uFilament;
attribute vec3 aColor;
attribute float aLevel;
varying vec3 vW;
varying vec3 vN;
varying vec3 vFil;
varying vec3 vColor;
varying float vLevel;
varying vec3 vLocal;
void main() {
  vLocal = position;
  mat4 m = modelMatrix * instanceMatrix;
  vec4 w = m * vec4(position, 1.0);
  vW = w.xyz;
  vN = normalize(mat3(m) * normal);
  vFil = (m * vec4(uFilament, 1.0)).xyz;
  vColor = aColor;
  vLevel = aLevel;
  gl_Position = projectionMatrix * viewMatrix * w;
}
`;

const GLASS_PARS = /* glsl */ `
uniform float uSize;
uniform float uBright;
uniform float uClear;
uniform float uDay;
uniform float uLobe;
uniform vec3 uEnvTop;
uniform vec3 uEnvBottom;
varying vec3 vW;
varying vec3 vN;
varying vec3 vFil;
varying vec3 vColor;
varying float vLevel;

vec3 envAt(vec3 R) {
  vec3 base = mix(uEnvBottom, uEnvTop, smoothstep(-0.5, 0.85, R.y)) * mix(1.0, 0.28, uDay);
  float a = exp((dot(R, normalize(vec3(-0.55, 0.62, 0.56))) - 1.0) * 26.0);
  float b = exp((dot(R, normalize(vec3(0.75, 0.3, 0.6))) - 1.0) * 12.0) * 0.4;
  float c = exp((dot(R, normalize(vec3(0.1, -0.9, 0.45))) - 1.0) * 6.0) * 0.12;
  return base + vec3(a + b + c) * uLobe;
}

float irradiance(vec3 p) {
  float d = length(vFil - p) / uSize;
  return 1.0 / (1.0 + d * d * 3.2);
}
`;

const GLASS_BACK_FRAG = /* glsl */ `
${GLASS_PARS}
void main() {
  vec3 Nin = -normalize(vN);
  vec3 V = normalize(cameraPosition - vW);
  float ndv = abs(dot(Nin, V));
  float rim = pow(1.0 - ndv, 2.0);
  vec3 toF = normalize(vFil - vW);
  float facing = max(dot(Nin, toF), 0.0);
  float lvl = vLevel * uBright;
  vec3 c = vColor;
  vec3 col;
  float alpha;
  if (uClear < 0.5) {
    vec3 absorb = pow(max(c, vec3(0.001)), vec3(1.4));
    float k = mix(0.08, 0.3, rim) * mix(0.4, 1.0, uDay);
    col = absorb * k * mix(0.2, 1.0, uDay);
    col += c * irradiance(vW) * facing * lvl * 0.28;
    alpha = k;
  } else {
    vec3 tint = mix(vec3(1.0), c, 0.4);
    col = tint * irradiance(vW) * facing * lvl * 0.06;
    alpha = mix(0.02, 0.08, rim) * mix(0.5, 1.0, uDay);
    col += tint * alpha * uDay;
  }
  gl_FragColor = vec4(col, alpha);
}
`;

const GLASS_FRONT_FRAG = /* glsl */ `
${GLASS_PARS}
uniform float uTip;
varying vec3 vLocal;
void main() {
  vec3 N = normalize(vN);
  vec3 V = normalize(cameraPosition - vW);
  float ndv = clamp(dot(N, V), 0.0, 1.0);
  float fres = 0.04 + 0.96 * pow(1.0 - ndv, 5.0);
  float rim = pow(1.0 - ndv, 2.2);
  vec3 c = vColor;
  float lvl = vLevel * uBright;
  vec3 dir = -V;
  float t = dot(vFil - cameraPosition, dir);
  float dist = length(cameraPosition + dir * t - vFil) / uSize;
  float core = exp(-dist * dist * 40.0);
  float halo = exp(-dist * dist * 9.0);
  float irr = irradiance(vW);
  vec3 env = envAt(reflect(-V, N));
  vec3 col;
  float alpha;
  if (uClear < 0.5) {
    vec3 absorb = pow(max(c, vec3(0.001)), vec3(1.0 + mix(1.3, 2.2, uDay) * rim));
    float k = mix(mix(0.1, 0.3, uDay), mix(0.72, 0.9, uDay), rim) * mix(0.35, 1.0, uDay);
    col = absorb * k * mix(0.18, mix(0.95, 0.7, rim), uDay);
    float tip = exp(-pow((vLocal.y - uTip) / uSize, 2.0) * 9.0);
    vec3 emit = c * halo * 0.7 + mix(c, vec3(1.0), 0.7) * core * 1.6;
    emit += c * irr * rim * 1.5 + c * tip * 0.55 * (0.4 + rim);
    col += emit * lvl;
    col += env * fres * 1.5;
    alpha = clamp(k + fres * 0.9, 0.0, 1.0);
  } else {
    vec3 tint = mix(vec3(1.0), c, 0.45);
    float k = mix(0.02, 0.12, rim) * mix(0.5, 1.0, uDay);
    col = tint * k * uDay;
    col += (tint * halo * 0.22 + tint * irr * rim * 0.14) * lvl;
    col += env * fres * 2.2;
    alpha = clamp(k + fres, 0.0, 1.0);
  }
  gl_FragColor = vec4(col, alpha);
}
`;

const FILAMENT_FRAG = /* glsl */ `
uniform float uBright;
uniform float uClear;
varying vec3 vW;
varying vec3 vN;
varying vec3 vFil;
varying vec3 vColor;
varying float vLevel;
void main() {
  vec3 hot = mix(vec3(1.0, 0.55, 0.22), vColor, uClear > 0.5 ? 0.25 : 0.5);
  float lvl = vLevel * uBright;
  vec3 col = vec3(0.05, 0.045, 0.04) + hot * lvl * mix(6.0, 9.0, uClear);
  gl_FragColor = vec4(col, 1.0);
}
`;

const DOWN_FRAG = /* glsl */ `
uniform sampler2D tSrc;
uniform vec2 uTexel;
uniform float uFirst;
uniform float uThreshold;
varying vec2 vUv;
vec3 s(vec2 o) { return texture2D(tSrc, vUv + uTexel * o).rgb; }
void main() {
  vec3 a = s(vec2(-2.0, 2.0)), b = s(vec2(0.0, 2.0)), c = s(vec2(2.0, 2.0));
  vec3 d = s(vec2(-2.0, 0.0)), e = s(vec2(0.0)), f = s(vec2(2.0, 0.0));
  vec3 g = s(vec2(-2.0, -2.0)), h = s(vec2(0.0, -2.0)), i = s(vec2(2.0, -2.0));
  vec3 j = s(vec2(-1.0, 1.0)), k = s(vec2(1.0, 1.0)), l = s(vec2(-1.0, -1.0)), m = s(vec2(1.0, -1.0));
  vec3 col = e * 0.125 + (a + c + g + i) * 0.03125 + (b + d + f + h) * 0.0625 + (j + k + l + m) * 0.125;
  if (uFirst > 0.5) {
    float br = max(col.r, max(col.g, col.b));
    float knee = uThreshold * 0.5;
    float soft = clamp(br - uThreshold + knee, 0.0, 2.0 * knee);
    soft = soft * soft / (4.0 * knee + 1e-4);
    col *= max(soft, br - uThreshold) / max(br, 1e-4);
    col = min(col, vec3(40.0));
  }
  gl_FragColor = vec4(col, 1.0);
}
`;

const UP_FRAG = /* glsl */ `
uniform sampler2D tSrc;
uniform vec2 uTexel;
uniform float uWeight;
varying vec2 vUv;
vec3 s(vec2 o) { return texture2D(tSrc, vUv + uTexel * o).rgb; }
void main() {
  vec3 col = s(vec2(0.0)) * 4.0;
  col += (s(vec2(-1.0, 0.0)) + s(vec2(1.0, 0.0)) + s(vec2(0.0, -1.0)) + s(vec2(0.0, 1.0))) * 2.0;
  col += s(vec2(-1.0, -1.0)) + s(vec2(1.0, -1.0)) + s(vec2(-1.0, 1.0)) + s(vec2(1.0, 1.0));
  gl_FragColor = vec4(col / 16.0 * uWeight, 1.0);
}
`;

const COMPOSITE_FRAG = /* glsl */ `
uniform sampler2D tScene;
uniform sampler2D tBloom;
uniform float uBloom;
varying vec2 vUv;
vec3 toSrgb(vec3 c) {
  return mix(c * 12.92, 1.055 * pow(max(c, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
}
void main() {
  vec4 sc = texture2D(tScene, vUv);
  vec3 col = sc.rgb + texture2D(tBloom, vUv).rgb * uBloom;
  float m = max(col.r, max(col.g, col.b));
  float t = min(1.0, m * (1.0 + m / 9.0) / (1.0 + m));
  vec3 hue = col / max(m, 1e-5);
  float white = smoothstep(1.4, 7.0, m);
  vec3 mapped = mix(hue, vec3(1.0), white * 0.8) * t;
  vec3 disp = toSrgb(mapped);
  float a = clamp(max(sc.a, max(disp.r, max(disp.g, disp.b))), 0.0, 1.0);
  gl_FragColor = vec4(min(disp, vec3(a)), a);
}
`;

const lathe = (profile: [number, number][], size: number, base: number, smoothPoints = 0) => {
  let pts = profile.map(([r, s]) => new THREE.Vector2(r * size, base - s * size));
  if (smoothPoints) {
    const curve = new THREE.SplineCurve(pts);
    pts = curve.getPoints(smoothPoints);
  }
  pts[pts.length - 1].x = 0;
  return new THREE.LatheGeometry(pts, 40);
};

const C9_PROFILE: [number, number][] = [
  [0.27, 0],
  [0.28, 0.1],
  [0.31, 0.2],
  [0.4, 0.32],
  [0.47, 0.47],
  [0.5, 0.64],
  [0.485, 0.84],
  [0.435, 1.04],
  [0.355, 1.25],
  [0.255, 1.44],
  [0.15, 1.6],
  [0.06, 1.7],
  [0, 1.73]
];

const GLOBE_PROFILE = (): [number, number][] => {
  const pts: [number, number][] = [
    [0.2, 0],
    [0.2, 0.18],
    [0.21, 0.29]
  ];
  const start = Math.asin(0.42);
  for (let i = 0; i <= 28; i++) {
    const a = start + ((Math.PI - start) * i) / 28;
    pts.push([0.5 * Math.sin(a), 0.78 - 0.5 * Math.cos(a)]);
  }
  return pts;
};

const buildBulbParts = (shape: 'c9' | 'globe', size: number, wireRadius: number) => {
  const socketLength = size * 0.78;
  const insert = size * 0.1;
  const base = -(socketLength - insert);
  const top = -wireRadius * 1.3;
  const socketProfile: [number, number][] = [
    [0, top],
    [0.17 * size, top],
    [0.2 * size, top - 0.04 * size],
    [0.25 * size, -0.17 * size],
    [0.27 * size, -0.25 * size],
    [0.28 * size, -0.3 * size],
    [0.262 * size, -0.335 * size],
    [0.28 * size, -0.37 * size],
    [0.28 * size, -0.45 * size],
    [0.262 * size, -0.485 * size],
    [0.28 * size, -0.52 * size],
    [0.29 * size, -0.63 * size],
    [0.31 * size, -0.7 * size],
    [0.316 * size, -socketLength + 0.025 * size],
    [0.302 * size, -socketLength],
    [0.262 * size, -socketLength]
  ];
  const body = new THREE.LatheGeometry(
    socketProfile.map(([r, y]) => new THREE.Vector2(r, y)),
    36
  );
  const clip = new THREE.CylinderGeometry(wireRadius * 2.5, wireRadius * 2.5, size * 0.46, 20, 1, false);
  clip.rotateZ(Math.PI / 2);
  const ridge = new THREE.CylinderGeometry(size * 0.14, size * 0.19, wireRadius * 2.2, 24, 1, false);
  ridge.translate(0, -wireRadius * 1.6, 0);
  const socket = mergeGeometries([body.toNonIndexed(), clip.toNonIndexed(), ridge.toNonIndexed()]);
  body.dispose();
  clip.dispose();
  ridge.dispose();

  const glass = shape === 'globe' ? lathe(GLOBE_PROFILE(), size, base) : lathe(C9_PROFILE, size, base, 64);
  const filamentAt = shape === 'globe' ? 0.74 : 0.42;
  const filamentLocal = new THREE.Vector3(0, base - filamentAt * size, 0);

  const path = (
    shape === 'globe'
      ? [
          [-0.05, 0.08],
          [-0.05, 0.5],
          [-0.17, 0.62],
          [-0.1, 0.86],
          [-0.02, 0.66],
          [0.02, 0.66],
          [0.1, 0.86],
          [0.17, 0.62],
          [0.05, 0.5],
          [0.05, 0.08]
        ]
      : [
          [-0.06, 0.05],
          [-0.06, 0.36],
          [-0.045, 0.42],
          [-0.02, 0.4],
          [0, 0.44],
          [0.02, 0.4],
          [0.045, 0.42],
          [0.06, 0.36],
          [0.06, 0.05]
        ]
  ).map(([x, s]) => new THREE.Vector3(x * size, base - s * size, 0));
  const filament = new THREE.TubeGeometry(
    new THREE.CatmullRomCurve3(path, false, 'centripetal'),
    96,
    Math.max(0.35, size * (shape === 'globe' ? 0.014 : 0.018)),
    5,
    false
  );

  return {
    socket,
    glass,
    filament,
    filamentLocal,
    tip: base - (shape === 'globe' ? 1.28 : 1.62) * size,
    reach: socketLength + size * 0.7
  };
};

const StringLights = ({
  colors = ['#ffb35c'],
  count = 14,
  shape = 'c9',
  bulbSize = 30,
  sag = 0.45,
  depth = 0.5,
  swing = 0.6,
  brightness = 1,
  glow = 0.8,
  twinkle = true,
  wireColor = '#1d2a20',
  intro = true,
  theme = 'dark',
  className = ''
}: StringLightsProps) => {
  const hostRef = useRef<HTMLDivElement>(null);
  const live = useRef({ colors, sag, depth, swing, brightness, glow, twinkle, wireColor, theme });

  useEffect(() => {
    const host = hostRef.current;
    if (!host) return undefined;
    const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false;
    let renderer: THREE.WebGLRenderer;
    try {
      renderer = new THREE.WebGLRenderer({
        alpha: true,
        antialias: false,
        premultipliedAlpha: true,
        powerPreference: 'high-performance'
      });
    } catch {
      return undefined;
    }
    renderer.autoClear = false;
    renderer.setClearColor(0x000000, 0);
    const canvas = renderer.domElement;
    canvas.className = 'string-lights-canvas';
    host.appendChild(canvas);

    const n = Math.max(2, Math.min(MAX_BULBS, Math.round(count)));
    const size = Math.max(8, bulbSize);
    const wireRadius = Math.max(1.1, size * 0.066);
    const parts = buildBulbParts(shape, size, wireRadius);
    const clear = shape === 'globe' ? 1 : 0;

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(30, 1, 1, 20000);

    const lightUniforms = {
      uCount: { value: n },
      uLightPos: { value: Array.from({ length: MAX_BULBS }, () => new THREE.Vector3()) },
      uLightCol: { value: Array.from({ length: MAX_BULBS }, () => new THREE.Vector3()) },
      uFalloff: { value: 1 / (size * size * 1.6) },
      uKey: { value: 0.05 },
      uAmbient: { value: 0.3 },
      uSpec: { value: 1 },
      uBase: { value: new THREE.Color(live.current.wireColor) },
      uEnvTop: { value: new THREE.Color(0.03, 0.03, 0.04) },
      uEnvBottom: { value: new THREE.Color(0.005, 0.005, 0.008) }
    };

    const plasticMaterial = new THREE.ShaderMaterial({
      vertexShader: PLASTIC_VERT,
      fragmentShader: PLASTIC_FRAG,
      uniforms: lightUniforms,
      side: THREE.DoubleSide
    });
    const socketMaterial = new THREE.ShaderMaterial({
      vertexShader: PLASTIC_VERT,
      fragmentShader: PLASTIC_FRAG,
      uniforms: lightUniforms,
      side: THREE.DoubleSide
    });
    const bulbUniforms = {
      uFilament: { value: parts.filamentLocal },
      uSize: { value: size },
      uBright: { value: 1 },
      uClear: { value: clear },
      uDay: { value: 0 },
      uLobe: { value: 0.5 },
      uTip: { value: parts.tip },
      uEnvTop: lightUniforms.uEnvTop,
      uEnvBottom: lightUniforms.uEnvBottom
    };
    const glassBlend = {
      transparent: true,
      depthWrite: false,
      blending: THREE.CustomBlending,
      blendSrc: THREE.OneFactor,
      blendDst: THREE.OneMinusSrcAlphaFactor,
      blendSrcAlpha: THREE.OneFactor,
      blendDstAlpha: THREE.OneMinusSrcAlphaFactor
    };
    const glassBackMaterial = new THREE.ShaderMaterial({
      vertexShader: BULB_VERT,
      fragmentShader: GLASS_BACK_FRAG,
      uniforms: bulbUniforms,
      side: THREE.BackSide,
      ...glassBlend
    });
    const glassMaterial = new THREE.ShaderMaterial({
      vertexShader: BULB_VERT,
      fragmentShader: GLASS_FRONT_FRAG,
      uniforms: bulbUniforms,
      side: THREE.FrontSide,
      ...glassBlend
    });
    const filamentMaterial = new THREE.ShaderMaterial({
      vertexShader: BULB_VERT,
      fragmentShader: FILAMENT_FRAG,
      uniforms: bulbUniforms
    });

    const colorAttr = new THREE.InstancedBufferAttribute(new Float32Array(n * 3), 3);
    const levelAttr = new THREE.InstancedBufferAttribute(new Float32Array(n), 1);
    colorAttr.setUsage(THREE.DynamicDrawUsage);
    levelAttr.setUsage(THREE.DynamicDrawUsage);
    parts.glass.setAttribute('aColor', colorAttr);
    parts.glass.setAttribute('aLevel', levelAttr);
    parts.filament.setAttribute('aColor', colorAttr);
    parts.filament.setAttribute('aLevel', levelAttr);

    const sockets = new THREE.InstancedMesh(parts.socket, socketMaterial, n);
    const glassBacks = new THREE.InstancedMesh(parts.glass, glassBackMaterial, n);
    const glasses = new THREE.InstancedMesh(parts.glass, glassMaterial, n);
    const filaments = new THREE.InstancedMesh(parts.filament, filamentMaterial, n);
    [sockets, glassBacks, glasses, filaments].forEach(mesh => {
      mesh.frustumCulled = false;
      mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
      scene.add(mesh);
    });
    glassBacks.renderOrder = 2;
    glasses.renderOrder = 3;

    const total = (n + 1) * NODES_PER_BULB + 1;
    const sub = 10;
    const maxSamples = (total - 1) * sub + 1;
    const wires = [0, 1].map(() => {
      const geometry = new THREE.BufferGeometry();
      const position = new THREE.BufferAttribute(new Float32Array(maxSamples * RING * 3), 3);
      const normal = new THREE.BufferAttribute(new Float32Array(maxSamples * RING * 3), 3);
      position.setUsage(THREE.DynamicDrawUsage);
      normal.setUsage(THREE.DynamicDrawUsage);
      geometry.setAttribute('position', position);
      geometry.setAttribute('normal', normal);
      const index: number[] = [];
      for (let i = 0; i < maxSamples - 1; i++) {
        for (let j = 0; j < RING; j++) {
          const a = i * RING + j;
          const b = i * RING + ((j + 1) % RING);
          const c = (i + 1) * RING + j;
          const d = (i + 1) * RING + ((j + 1) % RING);
          index.push(a, b, c, b, d, c);
        }
      }
      geometry.setIndex(index);
      const mesh = new THREE.Mesh(geometry, plasticMaterial);
      mesh.frustumCulled = false;
      scene.add(mesh);
      return { geometry, position, normal };
    });

    const quadGeometry = new THREE.BufferGeometry();
    quadGeometry.setAttribute(
      'position',
      new THREE.BufferAttribute(new Float32Array([-1, -1, 0, 3, -1, 0, -1, 3, 0]), 3)
    );
    const quadScene = new THREE.Scene();
    const quadCamera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);
    const quad = new THREE.Mesh(quadGeometry);
    quad.frustumCulled = false;
    quadScene.add(quad);

    const downMaterial = new THREE.ShaderMaterial({
      vertexShader: FULLSCREEN_VERT,
      fragmentShader: DOWN_FRAG,
      uniforms: {
        tSrc: { value: null },
        uTexel: { value: new THREE.Vector2() },
        uFirst: { value: 0 },
        uThreshold: { value: 1 }
      },
      depthTest: false,
      depthWrite: false
    });
    const upMaterial = new THREE.ShaderMaterial({
      vertexShader: FULLSCREEN_VERT,
      fragmentShader: UP_FRAG,
      uniforms: { tSrc: { value: null }, uTexel: { value: new THREE.Vector2() }, uWeight: { value: 1 } },
      depthTest: false,
      depthWrite: false,
      transparent: true,
      blending: THREE.AdditiveBlending
    });
    const compositeMaterial = new THREE.ShaderMaterial({
      vertexShader: FULLSCREEN_VERT,
      fragmentShader: COMPOSITE_FRAG,
      uniforms: { tScene: { value: null }, tBloom: { value: null }, uBloom: { value: 1 } },
      depthTest: false,
      depthWrite: false
    });

    const sceneTarget = new THREE.WebGLRenderTarget(1, 1, { type: THREE.HalfFloatType, samples: 4 });
    const mips = Array.from(
      { length: 6 },
      () =>
        new THREE.WebGLRenderTarget(1, 1, {
          type: THREE.HalfFloatType,
          depthBuffer: false,
          minFilter: THREE.LinearFilter,
          magFilter: THREE.LinearFilter
        })
    );

    let width = 1;
    let height = 1;
    let dist = 1;
    let visible = true;
    let raf = 0;
    let last = 0;
    let acc = 0;
    let clock = 0;
    let introStart = intro && !reduce ? -1 : -100;
    let settledFrames = 0;
    let dirty = true;

    const pos = new Float32Array(total * 3);
    const prev = new Float32Array(total * 3);
    const tips = new Float32Array(n * 3);
    const tipsPrev = new Float32Array(n * 3);
    const hover = new Float32Array(n);
    const pinned = { index: -1, x: 0, y: 0, z: 0, id: -1 };
    const left = new THREE.Vector3();
    const right = new THREE.Vector3();
    let segment = 1;

    const bulbNode = (i: number) => (i + 1) * NODES_PER_BULB;

    const updateAnchors = () => {
      const { depth: d, sag: s } = live.current;
      const zl = -Math.max(0, d) * width * 0.25;
      const zr = Math.max(0, d) * width * 0.04;
      const sy = height / 2 - 6;
      const reachX = width / 2 + size * 1.5;
      const kl = (dist - zl) / dist;
      const kr = (dist - zr) / dist;
      left.set(-reachX * kl, sy * kl, zl);
      right.set(reachX * kr, sy * kr, zr);
      const span = left.distanceTo(right);
      const targetDip = Math.max(24, Math.min(height * 0.34, 88)) * (0.35 + Math.max(0, Math.min(1, s)) * 0.85);
      const excess = Math.min(0.18, (targetDip * targetDip) / Math.max(1, 0.375 * span * span));
      segment = (span * (1 + excess)) / (total - 1);
    };

    const place = (falling: boolean) => {
      updateAnchors();
      const span = left.distanceTo(right);
      const length = segment * (total - 1);
      const dip = falling ? 0 : Math.sqrt(Math.max(0, 0.375 * span * (length - span)));
      for (let i = 0; i < total; i++) {
        const t = i / (total - 1);
        const k = i * 3;
        pos[k] = left.x + (right.x - left.x) * t;
        pos[k + 1] = left.y + (right.y - left.y) * t - dip * 4 * t * (1 - t);
        pos[k + 2] = left.z + (right.z - left.z) * t;
        prev[k] = pos[k];
        prev[k + 1] = pos[k + 1];
        prev[k + 2] = pos[k + 2];
      }
      for (let i = 0; i < n; i++) {
        const k = bulbNode(i) * 3;
        tips[i * 3] = pos[k];
        tips[i * 3 + 1] = pos[k + 1] - parts.reach;
        tips[i * 3 + 2] = pos[k + 2];
        tipsPrev.set(tips.subarray(i * 3, i * 3 + 3), i * 3);
      }
    };

    const clampReach = (x: number, y: number, z: number, index: number) => {
      let px = x;
      let py = y;
      let pz = z;
      for (let pass = 0; pass < 3; pass++) {
        const limits: [THREE.Vector3, number][] = [
          [left, index * segment * 0.995],
          [right, (total - 1 - index) * segment * 0.995]
        ];
        for (const [anchor, max] of limits) {
          const dx = px - anchor.x;
          const dy = py - anchor.y;
          const dz = pz - anchor.z;
          const d = Math.hypot(dx, dy, dz);
          if (d > max) {
            px = anchor.x + (dx / d) * max;
            py = anchor.y + (dy / d) * max;
            pz = anchor.z + (dz / d) * max;
          }
        }
      }
      return [px, py, pz];
    };

    const physics = (dt: number) => {
      const { swing: sw } = live.current;
      const damp = 0.9965 - (1 - Math.max(0, Math.min(1, sw))) * 0.012;
      const g = GRAVITY * dt * dt;
      for (let i = 1; i < total - 1; i++) {
        const k = i * 3;
        const vx = (pos[k] - prev[k]) * damp;
        const vy = (pos[k + 1] - prev[k + 1]) * damp;
        const vz = (pos[k + 2] - prev[k + 2]) * damp;
        prev[k] = pos[k];
        prev[k + 1] = pos[k + 1];
        prev[k + 2] = pos[k + 2];
        pos[k] += vx;
        pos[k + 1] += vy + g;
        pos[k + 2] += vz;
      }
      pos[0] = left.x;
      pos[1] = left.y;
      pos[2] = left.z;
      const e = (total - 1) * 3;
      pos[e] = right.x;
      pos[e + 1] = right.y;
      pos[e + 2] = right.z;
      if (pinned.index > 0) {
        const k = pinned.index * 3;
        const [x, y, z] = clampReach(pinned.x, pinned.y, pinned.z, pinned.index);
        pos[k] = x;
        pos[k + 1] = y;
        pos[k + 2] = z;
      }
      for (let it = 0; it < ITERATIONS; it++) {
        for (let i = 0; i < total - 1; i++) {
          const a = i * 3;
          const b = a + 3;
          const dx = pos[b] - pos[a];
          const dy = pos[b + 1] - pos[a + 1];
          const dz = pos[b + 2] - pos[a + 2];
          const d = Math.sqrt(dx * dx + dy * dy + dz * dz) || 1e-6;
          if (d <= segment) continue;
          const diff = (d - segment) / d;
          const fixedA = i === 0 || i === pinned.index;
          const fixedB = i + 1 === total - 1 || i + 1 === pinned.index;
          if (fixedA && fixedB) continue;
          const wa = fixedA ? 0 : fixedB ? 1 : 0.5;
          const wb = fixedB ? 0 : fixedA ? 1 : 0.5;
          pos[a] += dx * diff * wa;
          pos[a + 1] += dy * diff * wa;
          pos[a + 2] += dz * diff * wa;
          pos[b] -= dx * diff * wb;
          pos[b + 1] -= dy * diff * wb;
          pos[b + 2] -= dz * diff * wb;
        }
      }
      const tipDamp = 0.993 - (1 - Math.max(0, Math.min(1, sw))) * 0.02;
      for (let i = 0; i < n; i++) {
        const t = i * 3;
        const k = bulbNode(i) * 3;
        const vx = (tips[t] - tipsPrev[t]) * tipDamp;
        const vy = (tips[t + 1] - tipsPrev[t + 1]) * tipDamp;
        const vz = (tips[t + 2] - tipsPrev[t + 2]) * tipDamp;
        tipsPrev[t] = tips[t];
        tipsPrev[t + 1] = tips[t + 1];
        tipsPrev[t + 2] = tips[t + 2];
        tips[t] += vx;
        tips[t + 1] += vy + g;
        tips[t + 2] += vz;
        let dx = tips[t] - pos[k];
        let dy = tips[t + 1] - pos[k + 1];
        let dz = tips[t + 2] - pos[k + 2];
        const d = Math.hypot(dx, dy, dz) || 1e-6;
        dx /= d;
        dy /= d;
        dz /= d;
        if (-dy < TILT) {
          const horizontal = Math.hypot(dx, dz) || 1e-6;
          const hs = Math.sqrt(1 - TILT * TILT) / horizontal;
          dx *= hs;
          dz *= hs;
          dy = -TILT;
        }
        tips[t] = pos[k] + dx * parts.reach;
        tips[t + 1] = pos[k + 1] + dy * parts.reach;
        tips[t + 2] = pos[k + 2] + dz * parts.reach;
      }
    };

    const energy = () => {
      let sum = 0;
      for (let i = 0; i < total * 3; i++) sum += Math.abs(pos[i] - prev[i]);
      for (let i = 0; i < n * 3; i++) sum += Math.abs(tips[i] - tipsPrev[i]);
      return sum;
    };

    const matrix = new THREE.Matrix4();
    const ax = new THREE.Vector3();
    const ay = new THREE.Vector3();
    const az = new THREE.Vector3();
    const tangent = new THREE.Vector3();
    const filamentWorld = new THREE.Vector3();
    const tempColor = new THREE.Color();
    const warm = new THREE.Color('#ffb066');
    const colorCache = new Map<string, THREE.Color>();
    const colorOf = (hex: string) => {
      let c = colorCache.get(hex);
      if (!c) {
        c = new THREE.Color(hex);
        colorCache.set(hex, c);
      }
      return c;
    };

    const levels = new Float32Array(n);

    const updateBulbs = (time: number) => {
      const { colors: palette, twinkle: tw, brightness: br, theme: th } = live.current;
      const list = palette && palette.length ? palette : ['#ffb35c'];
      const introT = introStart >= 0 ? time - introStart : 100;
      for (let i = 0; i < n; i++) {
        const node = bulbNode(i) * 3;
        const t = i * 3;
        ay.set(pos[node] - tips[t], pos[node + 1] - tips[t + 1], pos[node + 2] - tips[t + 2]).normalize();
        const before = Math.max(0, bulbNode(i) - 1) * 3;
        const after = Math.min(total - 1, bulbNode(i) + 1) * 3;
        tangent
          .set(pos[after] - pos[before], pos[after + 1] - pos[before + 1], pos[after + 2] - pos[before + 2])
          .normalize();
        ax.copy(tangent).addScaledVector(ay, -tangent.dot(ay)).normalize();
        az.crossVectors(ax, ay);
        matrix.makeBasis(ax, ay, az);
        matrix.setPosition(pos[node], pos[node + 1], pos[node + 2]);
        sockets.setMatrixAt(i, matrix);
        glasses.setMatrixAt(i, matrix);
        glassBacks.setMatrixAt(i, matrix);
        filaments.setMatrixAt(i, matrix);

        const order = n > 1 ? i / (n - 1) : 0;
        const delay = 0.55 + order * 1.1 + hash(i + 3) * 0.12;
        const power = introT >= 100 ? 1 : smooth(delay, delay + 0.5, introT);
        const flick =
          introT < 100 && introT > delay && introT < delay + 0.32
            ? 0.65 + 0.35 * Math.sin((introT - delay) * 70 + i)
            : 1;
        let level = power * flick;
        if (tw && !reduce) {
          const phase = hash(i + 11) * 6.283;
          const speed = 0.6 + hash(i + 29) * 0.9;
          const breathe = 0.86 + 0.14 * Math.sin(time * speed + phase);
          const dipWave = Math.sin(time * 0.31 * speed + phase * 2.3) * 0.5 + 0.5;
          const dip = 1 - 0.62 * smooth(0.9, 1, dipWave);
          level *= breathe * dip;
        }
        hover[i] *= 0.92;
        level *= 1 + hover[i] * 0.35;
        levels[i] = level;

        const c = colorOf(list[i % list.length]);
        colorAttr.setXYZ(i, c.r, c.g, c.b);
        levelAttr.setX(i, level);

        filamentWorld.copy(parts.filamentLocal).applyMatrix4(matrix);
        lightUniforms.uLightPos.value[i].copy(filamentWorld);
        const lightTint = clear ? tempColor.copy(warm).lerp(c, 0.45) : c;
        const strength = level * br * (th === 'light' ? 0.55 : 1) * (clear ? 1.1 : 1.35) * size * size * 0.0042;
        lightUniforms.uLightCol.value[i].set(lightTint.r * strength, lightTint.g * strength, lightTint.b * strength);
      }
      sockets.instanceMatrix.needsUpdate = true;
      glasses.instanceMatrix.needsUpdate = true;
      glassBacks.instanceMatrix.needsUpdate = true;
      filaments.instanceMatrix.needsUpdate = true;
      colorAttr.needsUpdate = true;
      levelAttr.needsUpdate = true;
    };

    const center = new Float32Array(maxSamples * 3);
    const strand = new Float32Array(maxSamples * 3);
    const frameN = new THREE.Vector3();
    const frameB = new THREE.Vector3();
    const frameT = new THREE.Vector3();
    const tmp = new THREE.Vector3();

    const buildWires = () => {
      let count2 = 0;
      for (let i = 0; i < total - 1; i++) {
        const i0 = Math.max(0, i - 1) * 3;
        const i1 = i * 3;
        const i2 = (i + 1) * 3;
        const i3 = Math.min(total - 1, i + 2) * 3;
        for (let s = 0; s < sub; s++) {
          const t = s / sub;
          const t2 = t * t;
          const t3 = t2 * t;
          for (let c = 0; c < 3; c++) {
            const p0 = pos[i0 + c];
            const p1 = pos[i1 + c];
            const p2 = pos[i2 + c];
            const p3 = pos[i3 + c];
            center[count2 * 3 + c] =
              0.5 *
              (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
          }
          count2++;
        }
      }
      const e = (total - 1) * 3;
      center[count2 * 3] = pos[e];
      center[count2 * 3 + 1] = pos[e + 1];
      center[count2 * 3 + 2] = pos[e + 2];
      count2++;

      const pitch = wireRadius * 15;
      const offset = wireRadius * 0.96;
      for (let k = 0; k < 2; k++) {
        let arc = 0;
        frameN.set(0, 1, 0);
        for (let i = 0; i < count2; i++) {
          const a = Math.max(0, i - 1) * 3;
          const b = Math.min(count2 - 1, i + 1) * 3;
          frameT.set(center[b] - center[a], center[b + 1] - center[a + 1], center[b + 2] - center[a + 2]).normalize();
          if (i > 0) {
            arc += Math.hypot(
              center[i * 3] - center[i * 3 - 3],
              center[i * 3 + 1] - center[i * 3 - 2],
              center[i * 3 + 2] - center[i * 3 - 1]
            );
          }
          frameN.addScaledVector(frameT, -frameN.dot(frameT)).normalize();
          frameB.crossVectors(frameT, frameN);
          const angle = (arc / pitch) * Math.PI * 2 + k * Math.PI;
          const ca = Math.cos(angle) * offset;
          const sa = Math.sin(angle) * offset;
          strand[i * 3] = center[i * 3] + frameN.x * ca + frameB.x * sa;
          strand[i * 3 + 1] = center[i * 3 + 1] + frameN.y * ca + frameB.y * sa;
          strand[i * 3 + 2] = center[i * 3 + 2] + frameN.z * ca + frameB.z * sa;
        }
        const { position, normal, geometry } = wires[k];
        const P = position.array as Float32Array;
        const Nn = normal.array as Float32Array;
        frameN.set(0, 0, 1);
        for (let i = 0; i < count2; i++) {
          const a = Math.max(0, i - 1) * 3;
          const b = Math.min(count2 - 1, i + 1) * 3;
          frameT.set(strand[b] - strand[a], strand[b + 1] - strand[a + 1], strand[b + 2] - strand[a + 2]).normalize();
          frameN.addScaledVector(frameT, -frameN.dot(frameT));
          if (frameN.lengthSq() < 1e-8) frameN.set(0, 1, 0).addScaledVector(frameT, -frameT.y);
          frameN.normalize();
          frameB.crossVectors(frameT, frameN);
          for (let j = 0; j < RING; j++) {
            const phi = (j / RING) * Math.PI * 2;
            tmp.copy(frameN).multiplyScalar(Math.cos(phi)).addScaledVector(frameB, Math.sin(phi));
            const v = (i * RING + j) * 3;
            P[v] = strand[i * 3] + tmp.x * wireRadius;
            P[v + 1] = strand[i * 3 + 1] + tmp.y * wireRadius;
            P[v + 2] = strand[i * 3 + 2] + tmp.z * wireRadius;
            Nn[v] = tmp.x;
            Nn[v + 1] = tmp.y;
            Nn[v + 2] = tmp.z;
          }
        }
        position.needsUpdate = true;
        normal.needsUpdate = true;
        geometry.setDrawRange(0, (count2 - 1) * RING * 6);
      }
    };

    const applyTheme = () => {
      const { theme: th, wireColor: wc, brightness: br } = live.current;
      const day = th === 'light';
      lightUniforms.uBase.value.set(wc || '#1d2a20');
      lightUniforms.uKey.value = day ? 0.55 : 0.035;
      lightUniforms.uAmbient.value = day ? 1 : 1;
      lightUniforms.uSpec.value = day ? 0.7 : 0.55;
      lightUniforms.uEnvTop.value.setRGB(day ? 0.85 : 0.035, day ? 0.86 : 0.034, day ? 0.88 : 0.045);
      lightUniforms.uEnvBottom.value.setRGB(day ? 0.35 : 0.006, day ? 0.35 : 0.006, day ? 0.36 : 0.009);
      bulbUniforms.uDay.value = day ? 1 : 0;
      bulbUniforms.uLobe.value = day ? 3.2 : 0.9;
      bulbUniforms.uBright.value = Math.max(0, br) * (day ? 0.3 : 1);
      compositeMaterial.uniforms.uBloom.value = Math.max(0, live.current.glow) * (day ? 0.32 : 0.95);
    };

    const pass = (material: THREE.ShaderMaterial, target: THREE.WebGLRenderTarget | null, clearFirst: boolean) => {
      quad.material = material;
      renderer.setRenderTarget(target);
      if (clearFirst) renderer.clear();
      renderer.render(quadScene, quadCamera);
    };

    const render = () => {
      applyTheme();
      buildWires();
      renderer.setRenderTarget(sceneTarget);
      renderer.clear();
      renderer.render(scene, camera);
      let src: THREE.Texture = sceneTarget.texture;
      let sw = sceneTarget.width;
      let sh = sceneTarget.height;
      const used = mips.filter(m => m.width >= 4 && m.height >= 4);
      used.forEach((mip, i) => {
        downMaterial.uniforms.tSrc.value = src;
        downMaterial.uniforms.uTexel.value.set(1 / sw, 1 / sh);
        downMaterial.uniforms.uFirst.value = i === 0 ? 1 : 0;
        pass(downMaterial, mip, true);
        src = mip.texture;
        sw = mip.width;
        sh = mip.height;
      });
      for (let i = used.length - 1; i > 0; i--) {
        upMaterial.uniforms.tSrc.value = used[i].texture;
        upMaterial.uniforms.uTexel.value.set(1 / used[i].width, 1 / used[i].height);
        upMaterial.uniforms.uWeight.value = 1;
        pass(upMaterial, used[i - 1], false);
      }
      compositeMaterial.uniforms.tScene.value = sceneTarget.texture;
      compositeMaterial.uniforms.tBloom.value = used[0]?.texture ?? null;
      pass(compositeMaterial, null, true);
    };

    const resize = () => {
      const rect = host.getBoundingClientRect();
      const w = Math.max(1, Math.round(rect.width));
      const h = Math.max(1, Math.round(rect.height));
      const first = width === 1 && height === 1;
      if (!first && w === width && h === height) return;
      width = w;
      height = h;
      const dpr = Math.min(2, window.devicePixelRatio || 1);
      renderer.setPixelRatio(dpr);
      renderer.setSize(w, h, false);
      camera.aspect = w / h;
      dist = h / 2 / Math.tan((camera.fov * Math.PI) / 360);
      camera.position.set(0, 0, dist);
      camera.near = dist * 0.1;
      camera.far = dist * 4;
      camera.updateProjectionMatrix();
      sceneTarget.setSize(Math.round(w * dpr), Math.round(h * dpr));
      let mw = Math.round(w * dpr);
      let mh = Math.round(h * dpr);
      mips.forEach(mip => {
        mw = Math.max(1, Math.floor(mw / 2));
        mh = Math.max(1, Math.floor(mh / 2));
        mip.setSize(mw, mh);
      });
      const falling = first && introStart === -1;
      place(falling);
      if (!falling) for (let i = 0; i < 360; i++) physics(STEP);
      updateBulbs(clock);
      dirty = true;
      start();
    };

    const loop = (now: number) => {
      raf = 0;
      if (!visible) return;
      const frame = last ? Math.min(0.05, (now - last) / 1000) : 1 / 60;
      last = now;
      clock += frame;
      if (introStart === -1) introStart = clock;
      updateAnchors();
      acc += frame;
      let steps = 0;
      while (acc >= STEP && steps < 8) {
        physics(STEP);
        acc -= STEP;
        steps++;
      }
      if (steps === 8) acc = 0;
      updateBulbs(clock);
      const moving = energy() > 0.02 * total;
      const introBusy = introStart >= 0 && clock - introStart < 3.2;
      const animating = moving || introBusy || pinned.index > 0 || (live.current.twinkle && !reduce) || dirty;
      if (animating) {
        settledFrames = 0;
        render();
        dirty = false;
      } else {
        settledFrames++;
      }
      if (animating || settledFrames < 30) raf = requestAnimationFrame(loop);
    };

    function start() {
      if (!raf && visible) {
        last = 0;
        raf = requestAnimationFrame(loop);
      }
    }

    const ray = new THREE.Vector3();
    const screenPoint = new THREE.Vector3();
    const toScreen = (x: number, y: number, z: number) => {
      screenPoint.set(x, y, z).project(camera);
      return { x: (screenPoint.x + 1) * 0.5 * width, y: (1 - screenPoint.y) * 0.5 * height };
    };
    const toWorld = (sx: number, sy: number, z: number) => {
      ray
        .set((sx / width) * 2 - 1, -(sy / height) * 2 + 1, 0.5)
        .unproject(camera)
        .sub(camera.position)
        .normalize();
      const t = (z - camera.position.z) / ray.z;
      return [camera.position.x + ray.x * t, camera.position.y + ray.y * t, z];
    };
    const local = (event: PointerEvent) => {
      const rect = canvas.getBoundingClientRect();
      return { x: event.clientX - rect.left, y: event.clientY - rect.top };
    };

    const pick = (x: number, y: number) => {
      let best = -1;
      let bestDist = Infinity;
      for (let i = 0; i < n; i++) {
        const node = bulbNode(i) * 3;
        const t = i * 3;
        const cx = pos[node] + (tips[t] - pos[node]) * 0.92;
        const cy = pos[node + 1] + (tips[t + 1] - pos[node + 1]) * 0.92;
        const cz = pos[node + 2] + (tips[t + 2] - pos[node + 2]) * 0.92;
        const p = toScreen(cx, cy, cz);
        const scale = dist / (dist - cz);
        const d = Math.hypot(p.x - x, p.y - y);
        if (d < size * 1.1 * scale && d < bestDist) {
          best = bulbNode(i);
          bestDist = d;
        }
      }
      if (best > 0) return best;
      for (let i = 1; i < total - 1; i++) {
        const k = i * 3;
        const p = toScreen(pos[k], pos[k + 1], pos[k + 2]);
        const d = Math.hypot(p.x - x, p.y - y);
        if (d < 16 && d < bestDist) {
          best = i;
          bestDist = d;
        }
      }
      return best;
    };

    let lastPointer: { x: number; y: number } | null = null;

    const onDown = (event: PointerEvent) => {
      const p = local(event);
      const index = pick(p.x, p.y);
      if (index <= 0) return;
      const k = index * 3;
      const [x, y, z] = toWorld(p.x, p.y, pos[k + 2]);
      pinned.index = index;
      pinned.id = event.pointerId;
      pinned.x = x;
      pinned.y = y;
      pinned.z = z;
      canvas.setPointerCapture(event.pointerId);
      canvas.style.cursor = 'grabbing';
      start();
    };

    const onMove = (event: PointerEvent) => {
      const p = local(event);
      if (pinned.index > 0 && pinned.id === event.pointerId) {
        const [x, y] = toWorld(p.x, p.y, pinned.z);
        pinned.x = x;
        pinned.y = y;
        start();
        lastPointer = p;
        return;
      }
      const over = pick(p.x, p.y);
      canvas.style.cursor = over > 0 ? 'grab' : '';
      if (lastPointer && event.pointerType === 'mouse') {
        const vx = p.x - lastPointer.x;
        const vy = p.y - lastPointer.y;
        const speed = Math.hypot(vx, vy);
        if (speed > 0.5) {
          const push = 0.16 * Math.max(0.2, live.current.swing);
          const radius = Math.max(70, size * 3.5);
          for (let i = 1; i < total - 1; i++) {
            const k = i * 3;
            const s = toScreen(pos[k], pos[k + 1], pos[k + 2]);
            const d = Math.hypot(s.x - p.x, s.y - p.y);
            if (d > radius) continue;
            const f = (1 - d / radius) ** 2 * push;
            pos[k] += vx * f;
            pos[k + 1] -= vy * f;
            pos[k + 2] -= speed * f * 0.5;
          }
          for (let i = 0; i < n; i++) {
            const t = i * 3;
            const s = toScreen(tips[t], tips[t + 1], tips[t + 2]);
            const d = Math.hypot(s.x - p.x, s.y - p.y);
            if (d > radius) continue;
            const f = (1 - d / radius) ** 2;
            tips[t] += vx * f * push * 1.6;
            tips[t + 1] -= vy * f * push * 1.6;
            hover[i] = Math.max(hover[i], f);
          }
          start();
        }
      }
      lastPointer = p;
    };

    const onUp = (event: PointerEvent) => {
      if (pinned.id !== event.pointerId) return;
      pinned.index = -1;
      pinned.id = -1;
      canvas.style.cursor = '';
      start();
    };

    const onLeave = () => {
      lastPointer = null;
    };

    const observer = new ResizeObserver(resize);
    observer.observe(host);
    const io = new IntersectionObserver(entries => {
      visible = entries.some(entry => entry.isIntersecting);
      if (visible) {
        dirty = true;
        start();
      }
    });
    io.observe(host);
    canvas.addEventListener('pointerdown', onDown);
    window.addEventListener('pointermove', onMove);
    canvas.addEventListener('pointerup', onUp);
    canvas.addEventListener('pointercancel', onUp);
    window.addEventListener('pointerleave', onLeave);
    const onLost = (event: Event) => event.preventDefault();
    const onRestored = () => {
      dirty = true;
      start();
    };
    canvas.addEventListener('webglcontextlost', onLost);
    canvas.addEventListener('webglcontextrestored', onRestored);
    resize();
    const wake = () => {
      dirty = true;
      start();
    };
    (host as HTMLDivElement & { __wake?: () => void }).__wake = wake;

    return () => {
      cancelAnimationFrame(raf);
      observer.disconnect();
      io.disconnect();
      canvas.removeEventListener('pointerdown', onDown);
      window.removeEventListener('pointermove', onMove);
      canvas.removeEventListener('pointerup', onUp);
      canvas.removeEventListener('pointercancel', onUp);
      window.removeEventListener('pointerleave', onLeave);
      canvas.removeEventListener('webglcontextlost', onLost);
      canvas.removeEventListener('webglcontextrestored', onRestored);
      delete (host as HTMLDivElement & { __wake?: () => void }).__wake;
      parts.socket.dispose();
      parts.glass.dispose();
      parts.filament.dispose();
      wires.forEach(w => w.geometry.dispose());
      quadGeometry.dispose();
      [
        plasticMaterial,
        socketMaterial,
        glassBackMaterial,
        glassMaterial,
        filamentMaterial,
        downMaterial,
        upMaterial,
        compositeMaterial
      ].forEach(m => m.dispose());
      sceneTarget.dispose();
      mips.forEach(m => m.dispose());
      sockets.dispose();
      glasses.dispose();
      glassBacks.dispose();
      filaments.dispose();
      renderer.dispose();
      canvas.remove();
    };
  }, [count, shape, bulbSize, intro]);

  useEffect(() => {
    live.current = { colors, sag, depth, swing, brightness, glow, twinkle, wireColor, theme };
    (hostRef.current as (HTMLDivElement & { __wake?: () => void }) | null)?.__wake?.();
  }, [colors, sag, depth, swing, brightness, glow, twinkle, wireColor, theme]);

  return <div ref={hostRef} className={`string-lights-host ${className}`.trim()} />;
};

export default StringLights;
