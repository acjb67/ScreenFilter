package com.dsh.screenfilter;

final class Shaders {
    static final String VERTEX = """
attribute vec4 aPos;
attribute vec4 aTex;
uniform mat4 uMatrix;
varying vec2 vTex;
varying vec2 vImage;
void main() {
  gl_Position = aPos;
  vImage = aTex.xy;
  vTex = (uMatrix * aTex).xy;
}
""";
    private static final String BODY = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vTex;
varying vec2 vImage;
uniform samplerExternalOES uTex;
uniform vec2 uStepX, uStepY, uCenter;
uniform float uExposure, uBrightness, uContrast, uHighlights, uShadows, uGrayscale, uGamma;
uniform float uSat, uSatBoost, uVivid, uDynVivid, uTemp, uTintHue, uTintAmt, uHueShift;
uniform float uSharpen, uClarity, uBloom, uVignette, uGrain, uChroma;
uniform float uHDR, uMono, uInvert, uBypass, uTime;
uniform float uGainR, uGainG, uGainB;
uniform float uMixR, uMixG, uMixB, uMixC, uMixM, uMixY;
const vec3 W = vec3(0.2126, 0.7152, 0.0722);
float luma(vec3 c) { return dot(c, W); }
vec3 hueRotate(vec3 c, float deg) {
  if (abs(deg) < 0.01) return c;
  float a = radians(deg);
  float s = sin(a), co = cos(a);
  float y = dot(c, vec3(0.299, 0.587, 0.114));
  float i = dot(c, vec3(0.596, -0.274, -0.322));
  float q = dot(c, vec3(0.211, -0.523, 0.312));
  float i2 = i * co - q * s;
  float q2 = i * s + q * co;
  return vec3(y) + i2 * vec3(0.956, -0.272, -1.106)
                 + q2 * vec3(0.621, -0.647, 1.703);
}
vec3 hsv2rgb(vec3 c) {
  vec3 p = abs(fract(c.xxx + vec3(1.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
  return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}
float hueDist(float a, float b) {
  float d = abs(a - b); return min(d, 1.0 - d);
}
// 六色比重：红0 黄60 绿120 青180 蓝240 洋红300，±60° 平滑钟形
float bandWeight(float h, float center) {
  float d = abs(h - center);
  d = min(d, 1.0 - d);
  return 1.0 - smoothstep(0.0, 1.0/6.0, d);
}

vec3 applyMixer(vec3 c) {
  if (uMixR == 0.0 && uMixG == 0.0 && uMixB == 0.0 && uMixC == 0.0 && uMixM == 0.0 && uMixY == 0.0) return c;
  float mx = max(max(c.r, c.g), c.b);
  float mn = min(min(c.r, c.g), c.b);
  float d = mx - mn;
  if (d < 0.002) return c;
  float h = 0.0;
  if (mx == c.r) h = mod((c.g - c.b) / d, 6.0);
  else if (mx == c.g) h = (c.b - c.r) / d + 2.0;
  else h = (c.r - c.g) / d + 4.0;
  h = h / 6.0; if (h < 0.0) h += 1.0;
  float amount = 0.0;
  amount += uMixR * bandWeight(h, 0.0);
  amount += uMixY * bandWeight(h, 1.0/6.0);
  amount += uMixG * bandWeight(h, 2.0/6.0);
  amount += uMixC * bandWeight(h, 3.0/6.0);
  amount += uMixB * bandWeight(h, 4.0/6.0);
  amount += uMixM * bandWeight(h, 5.0/6.0);
  if (abs(amount) < 0.0005) return c;
  float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
  vec3 boosted = mix(vec3(l), c, clamp(1.0 + amount * 1.8, 0.0, 3.0));
  float dim = 1.0 + min(amount, 0.0) * 0.25;
  return boosted * dim;
}

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
void main() {
  vec2 uv = vTex;
  if (uBypass > 0.5) { gl_FragColor = vec4(texture2D(uTex, uv).rgb, 1.0); return; }
#ifdef LIGHT_PASS
  vec3 c = texture2D(uTex,uv).rgb;
#else
  vec3 c;
  if (uChroma > 0.001) {
    vec2 d = (uv - uCenter) * uChroma * 0.008;
    c = vec3(texture2D(uTex, uv + d).r, texture2D(uTex, uv).g, texture2D(uTex, uv - d).b);
  } else {
    c = texture2D(uTex, uv).rgb;
  }
  if (uSharpen > 0.001) {
    vec2 dx = uStepX * 1.8, dy = uStepY * 1.8;
    vec3 b = texture2D(uTex, uv + dx).rgb
           + texture2D(uTex, uv - dx).rgb
           + texture2D(uTex, uv + dy).rgb
           + texture2D(uTex, uv - dy).rgb;
    c += (c - b * 0.25) * uSharpen;
  }
  if (uClarity > 0.001) {
    vec2 dx = uStepX * 4.0, dy = uStepY * 4.0;
    vec3 b = texture2D(uTex, uv + dx).rgb
           + texture2D(uTex, uv - dx).rgb
           + texture2D(uTex, uv + dy).rgb
           + texture2D(uTex, uv - dy).rgb;
    c += (c - b * 0.25) * uClarity * 2.0;
  }
#endif
  c *= exp2(uExposure * 2.0);
  c += uBrightness * 0.30;
  if (uHDR > 0.001) {
    float l0 = clamp(luma(c), 0.0, 1.0);
    c *= (1.0 + uHDR * (1.0 - l0) * 0.85);
    c = c / (1.0 + uHDR * 0.45 * l0);
  }
  float l1 = clamp(luma(c), 0.0, 1.0);
  c += uHighlights * pow(l1, 2.0);
  c += uShadows * pow(1.0 - l1, 2.0);
  c = (c - 0.5) * (1.0 + uContrast) + 0.5;
  c = pow(max(c, vec3(1e-5)), vec3(1.0 / max(uGamma, 0.1)));
  c.r *= 1.0 + uTemp * 0.25;
  c.b *= 1.0 - uTemp * 0.25;
  c = hueRotate(c, uHueShift);
  float l2 = luma(c);
  c = mix(vec3(l2), c, uSat);
  if (uSatBoost > 0.001) {
    float mx = max(max(c.r, c.g), c.b);
    float mn = min(min(c.r, c.g), c.b);
    float s = clamp(mx - mn, 0.0, 1.0);
    c = mix(vec3(luma(c)), c, 1.0 + uSatBoost * s);
  }
  if (abs(uVivid) > 0.001) {
    float mx2 = max(max(c.r, c.g), c.b);
    float mn2 = min(min(c.r, c.g), c.b);
    float s2 = clamp(mx2 - mn2, 0.0, 1.0);
    c = mix(vec3(luma(c)), c, 1.0 + uVivid * (1.0 - s2) * 0.8);
  }
  if (uDynVivid > 0.001) {
    float l3 = clamp(luma(c), 0.0, 1.0);
    float protect = smoothstep(0.55, 0.95, l3);
    c = mix(vec3(l3), c, 1.0 + uDynVivid * (1.0 - protect));
  }
  if (uTintAmt > 0.001) {
    vec3 t = hsv2rgb(vec3(uTintHue, 0.85, 1.0));
    float l4 = clamp(luma(c), 0.0, 1.0);
    float mask = 1.0 - abs(l4 - 0.5) * 1.6;
    c += (t - 0.5) * uTintAmt * clamp(mask, 0.0, 1.0) * 0.55;
  }
#ifndef LIGHT_PASS
  if (uBloom > 0.001) {
    vec2 dx = uStepX * 10.0, dy = uStepY * 10.0;
    vec3 g = texture2D(uTex, uv + (dx + dy)).rgb
           + texture2D(uTex, uv - (dx + dy)).rgb
           + texture2D(uTex, uv + (dx - dy)).rgb
           + texture2D(uTex, uv - (dx - dy)).rgb;
    g *= 0.25;
    c += max(g - 0.6, 0.0) * uBloom * 2.0;
  }
#endif
  c *= vec3(uGainR, uGainG, uGainB);
  c = applyMixer(c);
  if (uGrayscale > 0.001) c = mix(c, vec3(luma(c)), uGrayscale);
  if (uMono > 0.5) c = vec3(luma(c));
  if (uInvert > 0.5) c = 1.0 - c;
  if (uVignette > 0.001) {
    float d = distance(vImage, vec2(0.5));
    c *= 1.0 - uVignette * smoothstep(0.3, 0.85, d);
  }
#ifndef LIGHT_PASS
  float n = hash(vImage * 1024.0 + uTime) - 0.5;
  c += n * (uGrain * 0.16);
#endif
  if (!(c.r == c.r) || !(c.g == c.g) || !(c.b == c.b)) c = texture2D(uTex, uv).rgb;
  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
""";
    static String fragment(boolean external, boolean lite) {
        return (external ? "#extension GL_OES_EGL_image_external : require\n" : "")
            + (lite ? "#define LIGHT_PASS 1\n" : "")
            + (external ? BODY : BODY.replace("samplerExternalOES","sampler2D"));
    }
}
