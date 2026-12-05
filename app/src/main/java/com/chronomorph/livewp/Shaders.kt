package com.chronomorph.livewp

object Shaders {
    const val VERT = """
attribute vec2 aPos;
uniform vec4 uRect;
varying vec2 vUV;
void main() {
    vUV = aPos;
    vec2 p = uRect.xy + aPos * uRect.zw;
    gl_Position = vec4(p.x * 2.0 - 1.0, 1.0 - p.y * 2.0, 0.0, 1.0);
}
"""

    const val OES_VERT = """
attribute vec2 aPos;
uniform mat4 uMat;
varying vec2 vUV;
void main() {
    gl_Position = vec4(aPos * 2.0 - 1.0, 0.0, 1.0);
    vUV = (uMat * vec4(aPos.x, 1.0 - aPos.y, 0.0, 1.0)).xy;
}
"""

    const val OES_FRAG = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
varying vec2 vUV;
uniform samplerExternalOES uTex;
void main() { gl_FragColor = texture2D(uTex, vUV); }
"""

    const val OVERLAY_FRAG = """
precision mediump float;
varying vec2 vUV;
uniform sampler2D uTex;
void main() { gl_FragColor = texture2D(uTex, vUV); }
"""

    const val MASK_FRAG = """
precision mediump float;
varying vec2 vUV;
uniform vec4 uC1;
uniform vec4 uC2;
uniform float uAng;
uniform float uPos;
uniform float uOp;
uniform float uRadial;
void main() {
    vec2 q = vUV - 0.5;
    float t;
    if (uRadial > 0.5) {
        t = clamp(length(q) * 1.4142, 0.0, 1.0);
    } else {
        t = clamp(dot(q, vec2(cos(uAng), sin(uAng))) + 0.5, 0.0, 1.0);
    }
    t = smoothstep(uPos - 0.35, uPos + 0.35, t);
    vec4 c = mix(uC1, uC2, t);
    c.a *= uOp;
    gl_FragColor = vec4(c.rgb * c.a, c.a);
}
"""

    const val CELL_FRAG = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vUV;
uniform sampler2D uTexA;
uniform sampler2D uTexB;
uniform vec4 uXfA;
uniform vec4 uXfB;
uniform float uEnhA;
uniform float uEnhB;
uniform float uProg;
uniform int uTrans;
uniform float uTime;
uniform float uAspect;
uniform vec4 uCell;
uniform vec4 uBorder;
uniform vec4 uBg;
uniform vec4 uInvSz;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

bool inb(vec2 t) { return t.x >= 0.0 && t.x <= 1.0 && t.y >= 0.0 && t.y <= 1.0; }

vec4 smp(sampler2D s, vec2 t, float enh, vec2 d) {
    vec4 c = texture2D(s, t);
    if (enh > 0.001) {
        vec3 n = texture2D(s, t + vec2(d.x, 0.0)).rgb + texture2D(s, t - vec2(d.x, 0.0)).rgb
               + texture2D(s, t + vec2(0.0, d.y)).rgb + texture2D(s, t - vec2(0.0, d.y)).rgb;
        c.rgb = clamp(c.rgb + (c.rgb - n * 0.25) * enh * 1.6, 0.0, 1.0);
    }
    return c;
}

vec4 sampA(vec2 uv) {
    vec2 t = uv * uXfA.xy + uXfA.zw;
    if (!inb(t)) return vec4(uBg.rgb, 1.0);
    return smp(uTexA, t, uEnhA, max(uXfA.xy / uCell.xy, uInvSz.xy));
}

vec4 sampB(vec2 uv) {
    vec2 t = uv * uXfB.xy + uXfB.zw;
    if (!inb(t)) return vec4(uBg.rgb, 1.0);
    return smp(uTexB, t, uEnhB, max(uXfB.xy / uCell.xy, uInvSz.zw));
}

vec2 rot2(vec2 v, float a) {
    float c = cos(a); float s = sin(a);
    return vec2(v.x * c - v.y * s, v.x * s + v.y * c);
}

vec4 trans(vec2 uv) {
    float p = uProg;
    if (p <= 0.0) return sampA(uv);
    if (p >= 1.0) return sampB(uv);
    int T = uTrans;
    float g = sin(p * 3.14159265);
    vec2 q = (uv - 0.5) * vec2(uAspect, 1.0);
    if (T == 0) { return p < 0.5 ? sampA(uv) : sampB(uv); }
    if (T == 1) { return mix(sampA(uv), sampB(uv), p); }
    if (T == 2) { if (uv.x + p < 1.0) return sampA(vec2(uv.x + p, uv.y)); return sampB(vec2(uv.x + p - 1.0, uv.y)); }
    if (T == 3) { if (uv.x - p > 0.0) return sampA(vec2(uv.x - p, uv.y)); return sampB(vec2(uv.x - p + 1.0, uv.y)); }
    if (T == 4) { if (uv.y + p < 1.0) return sampA(vec2(uv.x, uv.y + p)); return sampB(vec2(uv.x, uv.y + p - 1.0)); }
    if (T == 5) { if (uv.y - p > 0.0) return sampA(vec2(uv.x, uv.y - p)); return sampB(vec2(uv.x, uv.y - p + 1.0)); }
    if (T == 6) { if (uv.x > 1.0 - p) return sampB(vec2(uv.x - (1.0 - p), uv.y)); return sampA(uv); }
    if (T == 7) { if (uv.x < 1.0 - p) return sampA(vec2(uv.x + p, uv.y)); return sampB(uv); }
    if (T == 8) {
        vec2 za = (uv - 0.5) / (1.0 + p * 2.0) + 0.5;
        return mix(sampA(za), sampB(uv), smoothstep(0.3, 1.0, p));
    }
    if (T == 9) {
        vec2 zb = (uv - 0.5) / (1.0 + (1.0 - p) * 2.0) + 0.5;
        return mix(sampA(uv), sampB(zb), smoothstep(0.0, 0.7, p));
    }
    if (T == 10) { float m = smoothstep(uv.x - 0.02, uv.x + 0.02, p * 1.04 - 0.02); return mix(sampA(uv), sampB(uv), m); }
    if (T == 11) { float m = smoothstep((1.0 - uv.x) - 0.02, (1.0 - uv.x) + 0.02, p * 1.04 - 0.02); return mix(sampA(uv), sampB(uv), m); }
    if (T == 12) { float m = smoothstep(uv.y - 0.02, uv.y + 0.02, p * 1.04 - 0.02); return mix(sampA(uv), sampB(uv), m); }
    if (T == 13) { float m = smoothstep((1.0 - uv.y) - 0.02, (1.0 - uv.y) + 0.02, p * 1.04 - 0.02); return mix(sampA(uv), sampB(uv), m); }
    if (T == 14) {
        float r = p * (0.5 * sqrt(uAspect * uAspect + 1.0) + 0.05);
        float m = 1.0 - smoothstep(r - 0.02, r + 0.02, length(q));
        return mix(sampA(uv), sampB(uv), m);
    }
    if (T == 15) {
        float r = p * (0.5 * (uAspect + 1.0) + 0.05);
        float m = 1.0 - smoothstep(r - 0.02, r + 0.02, abs(q.x) + abs(q.y));
        return mix(sampA(uv), sampB(uv), m);
    }
    if (T == 16) {
        float a = atan(q.x, -q.y);
        if (a < 0.0) a += 6.2831853;
        a /= 6.2831853;
        float m = 1.0 - smoothstep(p - 0.01, p + 0.01, a);
        return mix(sampA(uv), sampB(uv), m * step(0.001, p));
    }
    if (T == 17) {
        float n = hash(floor(uv * vec2(uAspect, 1.0) * 40.0));
        float m = clamp((p * 1.25 - n) * 8.0, 0.0, 1.0);
        return mix(sampA(uv), sampB(uv), m);
    }
    if (T == 18) {
        float n = mix(900.0, 14.0, g);
        vec2 u2 = floor(uv * n) / n + 0.5 / n;
        return mix(sampA(u2), sampB(u2), smoothstep(0.35, 0.65, p));
    }
    if (T == 19) {
        float tk = floor(uTime * 20.0);
        float band = floor(uv.y * mix(8.0, 30.0, hash(vec2(tk, 1.0))));
        float n = hash(vec2(band, tk));
        float off = (n - 0.5) * 0.3 * g * step(0.5, hash(vec2(band, tk + 7.0)));
        vec2 u2 = vec2(uv.x + off, uv.y);
        float sp = 0.02 * g;
        vec4 a = vec4(sampA(u2 + vec2(sp, 0.0)).r, sampA(u2).g, sampA(u2 - vec2(sp, 0.0)).b, 1.0);
        vec4 b = vec4(sampB(u2 + vec2(sp, 0.0)).r, sampB(u2).g, sampB(u2 - vec2(sp, 0.0)).b, 1.0);
        float sel = step(hash(vec2(floor(uv.y * 24.0), 5.0)), p);
        return mix(a, b, sel);
    }
    if (T == 20) {
        float s = 0.03 * g;
        float r = mix(sampA(uv + vec2(s, 0.0)).r, sampB(uv + vec2(s, 0.0)).r, p);
        float gg = mix(sampA(uv).g, sampB(uv).g, p);
        float b = mix(sampA(uv - vec2(s, 0.0)).b, sampB(uv - vec2(s, 0.0)).b, p);
        return vec4(r, gg, b, 1.0);
    }
    if (T == 21) {
        float r = g * 0.03;
        vec4 acc = mix(sampA(uv), sampB(uv), p);
        acc += mix(sampA(uv + vec2(r, 0.0)), sampB(uv + vec2(r, 0.0)), p);
        acc += mix(sampA(uv - vec2(r, 0.0)), sampB(uv - vec2(r, 0.0)), p);
        acc += mix(sampA(uv + vec2(0.0, r)), sampB(uv + vec2(0.0, r)), p);
        acc += mix(sampA(uv - vec2(0.0, r)), sampB(uv - vec2(0.0, r)), p);
        return acc / 5.0;
    }
    if (T == 22) {
        float rr = length(q);
        float ang = g * 5.0 * (1.0 - smoothstep(0.0, 0.7, rr));
        vec2 u2 = rot2(q, ang) / vec2(uAspect, 1.0) + 0.5;
        return mix(sampA(u2), sampB(u2), smoothstep(0.4, 0.6, p));
    }
    if (T == 23) {
        float d = length(q);
        vec2 dir = d > 0.0001 ? q / d : vec2(0.0);
        float w = sin(d * 40.0 - p * 20.0) * 0.02 * g;
        vec2 u2 = uv + dir * w / vec2(uAspect, 1.0);
        return mix(sampA(u2), sampB(u2), smoothstep(0.3, 0.7, p));
    }
    if (T == 24) {
        vec2 cell = floor(uv * vec2(8.0 * uAspect, 8.0));
        float th = mod(cell.x + cell.y, 2.0) * 0.5;
        float m = smoothstep(th, th + 0.5, p);
        return mix(sampA(uv), sampB(uv), m);
    }
    if (T == 25) {
        float f = fract(uv.y * 12.0);
        float m = smoothstep(f - 0.03, f + 0.03, p * 1.06 - 0.03);
        return mix(sampA(uv), sampB(uv), m);
    }
    if (T == 26) {
        vec4 w = vec4(1.0);
        if (p < 0.5) return mix(sampA(uv), w, p * 2.0);
        return mix(w, sampB(uv), (p - 0.5) * 2.0);
    }
    if (T == 27) {
        vec4 k = vec4(0.0, 0.0, 0.0, 1.0);
        if (p < 0.5) return mix(sampA(uv), k, p * 2.0);
        return mix(k, sampB(uv), (p - 0.5) * 2.0);
    }
    if (T == 28) {
        float ang = (1.0 - p) * 3.0;
        float s = mix(0.2, 1.0, p);
        vec2 u2 = rot2(q, -ang) / s / vec2(uAspect, 1.0) + 0.5;
        return mix(sampA(uv), sampB(u2), smoothstep(0.0, 0.5, p));
    }
    // 29: split open
    float gap = p * 0.5;
    if (abs(uv.x - 0.5) < gap) return sampB(uv);
    if (uv.x < 0.5) return sampA(vec2(uv.x + gap, uv.y));
    return sampA(vec2(uv.x - gap, uv.y));
}

void main() {
    vec4 c = trans(vUV);
    float alpha = 1.0;
    vec3 col = c.rgb;
    if (uCell.z > 0.5 || uCell.w > 0.5) {
        vec2 pc = (vUV - 0.5) * uCell.xy;
        vec2 hs = uCell.xy * 0.5;
        float rad = min(uCell.z, min(hs.x, hs.y));
        vec2 d = abs(pc) - hs + vec2(rad);
        float sd = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - rad;
        alpha = clamp(0.5 - sd, 0.0, 1.0);
        float bm = clamp(sd + uCell.w + 0.5, 0.0, 1.0) * step(0.5, uCell.w);
        col = mix(col, uBorder.rgb, bm * uBorder.a);
    }
    gl_FragColor = vec4(col * alpha, alpha);
}
"""

    const val FX_FRAG = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vUV;
uniform sampler2D uScene;
uniform float uTime;
uniform float uAspect;
uniform vec2 uRes;
uniform vec4 uAdj;
uniform vec4 uFx1;
uniform vec4 uFx2;
uniform vec4 uFx3;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

vec3 sc(vec2 uv) { return texture2D(uScene, vec2(uv.x, 1.0 - uv.y)).rgb; }

vec3 hueShift(vec3 c, float a) {
    const mat3 toYIQ = mat3(0.299, 0.596, 0.211, 0.587, -0.274, -0.523, 0.114, -0.322, 0.312);
    const mat3 fromYIQ = mat3(1.0, 1.0, 1.0, 0.956, -0.272, -1.106, 0.621, -0.647, 1.703);
    vec3 y = toYIQ * c;
    float cs = cos(a); float sn = sin(a);
    y.yz = vec2(y.y * cs - y.z * sn, y.y * sn + y.z * cs);
    return fromYIQ * y;
}

void main() {
    vec2 uv = vUV;
    vec2 uv0 = vUV;
    if (uFx2.z > 0.001) { float n = mix(500.0, 24.0, uFx2.z); uv = floor(uv * n) / n + 0.5 / n; }
    if (uFx3.y > 0.001) { uv.x += sin(uv.y * 18.0 + uTime * 2.0) * 0.012 * uFx3.y; }
    vec2 off = vec2(0.0);
    float gl = uFx3.z;
    if (gl > 0.001) {
        float tk = floor(uTime * 12.0);
        float burst = step(0.78 - gl * 0.45, hash(vec2(tk, 3.0)));
        float band = floor(uv.y * mix(10.0, 40.0, hash(vec2(tk, 9.0))));
        float n = hash(vec2(band, tk));
        uv.x += (n - 0.5) * 0.25 * gl * burst * step(0.6, hash(vec2(band, tk + 2.0)));
        off.x += 0.012 * gl * burst;
    }
    off += (uv - 0.5) * uFx3.x * 0.03;
    vec3 col;
    if (length(off) > 0.0001) {
        col = vec3(sc(uv + off).r, sc(uv).g, sc(uv - off).b);
    } else {
        col = sc(uv);
    }
    if (uFx1.x > 0.001) {
        float r = uFx1.x * 0.02;
        float ry = r * uAspect;
        vec3 acc = col;
        acc += sc(uv + vec2(r, 0.0));
        acc += sc(uv - vec2(r, 0.0));
        acc += sc(uv + vec2(0.0, ry));
        acc += sc(uv - vec2(0.0, ry));
        acc += sc(uv + vec2(r, ry) * 0.7);
        acc += sc(uv - vec2(r, ry) * 0.7);
        acc += sc(uv + vec2(r, -ry) * 0.7);
        acc += sc(uv - vec2(r, -ry) * 0.7);
        col = acc / 9.0;
    } else if (uFx3.w > 0.001) {
        vec2 d = 1.0 / uRes;
        vec3 n = sc(uv + vec2(d.x, 0.0)) + sc(uv - vec2(d.x, 0.0)) + sc(uv + vec2(0.0, d.y)) + sc(uv - vec2(0.0, d.y));
        col = clamp(col + (col - n * 0.25) * uFx3.w * 1.6, 0.0, 1.0);
    }
    col = (col - 0.5) * uAdj.w + 0.5 + uAdj.z;
    float l = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(l), col, uAdj.y);
    if (abs(uAdj.x) > 0.0001) col = hueShift(col, uAdj.x);
    if (uFx1.w > 0.001) {
        vec3 sep = vec3(dot(col, vec3(0.393, 0.769, 0.189)), dot(col, vec3(0.349, 0.686, 0.168)), dot(col, vec3(0.272, 0.534, 0.131)));
        col = mix(col, sep, uFx1.w);
    }
    if (uFx2.x > 0.001) { float lg = dot(col, vec3(0.299, 0.587, 0.114)); col = mix(col, vec3(lg), uFx2.x); }
    if (uFx2.y > 0.001) { float n = mix(256.0, 3.0, uFx2.y); col = floor(col * n + 0.5) / n; }
    if (uFx2.w > 0.001) { col *= 1.0 - uFx2.w * 0.5 * (0.5 + 0.5 * sin(gl_FragCoord.y * 3.14159)); }
    if (uFx1.y > 0.001) { float v = 1.0 - smoothstep(0.15, 0.85, length(uv0 - 0.5)); col *= mix(1.0, v, uFx1.y); }
    if (uFx1.z > 0.001) { col += (hash(uv0 * uRes + fract(uTime)) - 0.5) * uFx1.z * 0.4; }
    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
