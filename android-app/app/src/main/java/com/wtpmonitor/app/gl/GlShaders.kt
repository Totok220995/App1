package com.wtpmonitor.app.gl

import android.opengl.GLES30
import android.util.Log

object GlShaders {
    private const val TAG = "WtpGlShaders"

    fun compileProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val status = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile error ($type): ${GLES30.glGetShaderInfoLog(s)}")
        }
        return s
    }

    const val LIT_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec3 aColor;

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform mat4 uLightVP;
uniform vec2 uUvOffset;
uniform float uTime;
uniform float uWindStrength;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUv;
out vec3 vColor;
out vec4 vShadowPos;

void main() {
    vec3 p = aPos;
    vec4 world = uModel * vec4(p, 1.0);
    if (uWindStrength > 0.001) {
        float h = max(0.0, p.y - 0.8);
        float ph = world.x * 0.25 + world.z * 0.19;
        world.x += sin(uTime * 1.45 + ph + p.y * 0.4) * uWindStrength * h;
        world.z += cos(uTime * 1.15 + ph * 1.3) * uWindStrength * 0.7 * h;
    }
    vWorldPos = world.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vUv = aUv + uUvOffset;
    vColor = aColor;
    vShadowPos = uLightVP * world;
    gl_Position = uViewProj * world;
}
"""

    const val LIT_FS = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;
in vec3 vColor;
in vec4 vShadowPos;

uniform sampler2D uTex;
uniform sampler2D uShadowMap;
uniform float uShadowEnabled;

uniform vec3 uCamPos;
uniform vec3 uLightDir;
uniform vec3 uLightColor;
uniform float uLightIntensity;
uniform vec3 uHemiSky;
uniform vec3 uHemiGround;
uniform float uHemiIntensity;
uniform vec3 uFogColor;
uniform float uFogNear;
uniform float uFogFar;

uniform vec3 uTint;
uniform vec3 uEmissive;
uniform float uAlpha;
uniform float uRoughness;
uniform float uMetallic;
uniform float uExposure;
uniform float uNightFactor;

out vec4 fragColor;

float computeShadow(vec4 sp, float ndl) {
    if (uShadowEnabled < 0.5) return 0.0;
    vec3 proj = sp.xyz / sp.w;
    proj = proj * 0.5 + 0.5;
    if (proj.z > 0.999 || proj.x < 0.002 || proj.x > 0.998 || proj.y < 0.002 || proj.y > 0.998) {
        return 0.0;
    }
    float bias = max(0.0009, 0.0032 * (1.0 - ndl));
    vec2 texel = 1.0 / vec2(2048.0);
    float shadow = 0.0;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            float d = texture(uShadowMap, proj.xy + vec2(float(x), float(y)) * texel).r;
            shadow += (proj.z - bias > d) ? 1.0 : 0.0;
        }
    }
    return shadow / 9.0;
}

void main() {
    vec4 tex = texture(uTex, vUv);
    vec3 base = tex.rgb * vColor * uTint;
    // sRGB -> Linear approximation for richer shading
    base = pow(max(base, vec3(0.0001)), vec3(2.2));

    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    if (dot(N, V) < 0.0) N = -N;
    vec3 L = normalize(uLightDir);
    vec3 H = normalize(L + V);

    float ndl = max(dot(N, L), 0.0);
    float shadow = computeShadow(vShadowPos, ndl);

    // Hemisphere sky/ground bounce ambient
    float hemiMix = N.y * 0.5 + 0.5;
    vec3 hemi = mix(pow(uHemiGround, vec3(2.2)), pow(uHemiSky, vec3(2.2)), hemiMix) * uHemiIntensity;

    // Diffuse + Blinn-Phong specular scaled by metallic/roughness
    vec3 lightLin = pow(uLightColor, vec3(2.2)) * uLightIntensity;
    vec3 diff = base * (1.0 - uMetallic * 0.55) * ndl * lightLin * (1.0 - shadow * 0.72);
    float shin = mix(96.0, 8.0, clamp(uRoughness, 0.05, 1.0));
    vec3 f0 = mix(vec3(0.04), base, uMetallic);
    float specAmt = pow(max(dot(N, H), 0.0), shin) * mix(0.65, 0.08, uRoughness);
    vec3 spec = f0 * specAmt * lightLin * (1.0 - shadow * 0.85) * (1.0 + uMetallic * 1.4);

    // Subtle atmospheric Fresnel rim on shiny surfaces & water
    float fres = pow(1.0 - max(dot(N, V), 0.0), 3.0);
    vec3 envRefl = mix(pow(uHemiSky, vec3(2.2)), pow(uFogColor, vec3(2.2)), 0.45) * fres * (1.0 - uRoughness) * 0.55;

    // Subtle warm night fill around central facility area
    float centerDist = length(vWorldPos.xz - vec2(2.0, -8.0));
    float warmPool = uNightFactor * exp(-centerDist * 0.025) * 0.16;
    vec3 nightFill = vec3(1.0, 0.70, 0.36) * warmPool * base;

    vec3 col = hemi * base + diff + spec + envRefl + nightFill + pow(max(uEmissive, vec3(0.0)), vec3(2.2));

    // Distance fog
    float dist = length(uCamPos - vWorldPos);
    float fogK = clamp((dist - uFogNear) / max(uFogFar - uFogNear, 1.0), 0.0, 1.0);
    col = mix(col, pow(uFogColor, vec3(2.2)), fogK);

    // Exposure + ACES-like filmic tone map + linear -> sRGB
    col *= uExposure;
    col = (col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14);
    col = pow(clamp(col, 0.0, 1.0), vec3(1.0 / 2.2));

    fragColor = vec4(col, tex.a * uAlpha);
}
"""

    const val SHADOW_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uModel;
uniform mat4 uLightVP;
void main() {
    gl_Position = uLightVP * uModel * vec4(aPos, 1.0);
}
"""

    const val SHADOW_FS = """#version 300 es
precision mediump float;
void main() {
}
"""

    const val SKY_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uViewProj;
uniform vec3 uCamPos;
out vec3 vDir;
void main() {
    vDir = normalize(aPos);
    vec3 world = aPos * 380.0 + uCamPos;
    vec4 clip = uViewProj * vec4(world, 1.0);
    gl_Position = clip.xyww;
}
"""

    const val SKY_FS = """#version 300 es
precision highp float;
in vec3 vDir;

uniform vec3 uSunDir;
uniform vec3 uMoonDir;
uniform vec3 uZenColor;
uniform vec3 uHorColor;
uniform vec3 uGroundColor;
uniform vec3 uCloudColor;
uniform vec3 uSunColor;
uniform float uSunAmt;
uniform float uMoonAmt;
uniform float uStarsAmt;
uniform float uGlowAmt;
uniform float uTime;

out vec4 fragColor;

float hash2(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}
float hash3(vec3 p) {
    return fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453);
}
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash2(i), hash2(i + vec2(1.0, 0.0)), f.x),
        mix(hash2(i + vec2(0.0, 1.0)), hash2(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

void main() {
    vec3 v = normalize(vDir);
    float y = max(v.y, 0.0);
    vec3 c = mix(uHorColor, uZenColor, pow(y, 0.52));

    float s = max(dot(v, normalize(uSunDir)), 0.0);
    c += uSunColor * uGlowAmt * (pow(s, 6.0) * 0.55 * (1.0 - y * 0.5) + pow(s, 2.0) * 0.14 * (1.0 - y));

    if (uStarsAmt > 0.01 && v.y > 0.0) {
        float r = hash3(floor(v * 340.0));
        float tw = 0.65 + 0.35 * sin(uTime * 2.2 + r * 70.0);
        c += vec3(0.86, 0.93, 1.0) * smoothstep(0.9965, 1.0, r) * tw * uStarsAmt * smoothstep(0.04, 0.32, v.y);
    }

    vec2 p = v.xz / (v.y + 0.19) * 1.45 + vec2(uTime * 0.008, uTime * 0.004);
    float f = noise(p) * 0.55 + noise(p * 2.3) * 0.28 + noise(p * 5.0) * 0.17;
    float cm = smoothstep(0.51, 0.78, f) * smoothstep(0.0, 0.18, v.y);
    c = mix(c, uCloudColor, cm * 0.88);

    c += uSunColor * (pow(s, 480.0) * 1.15 + pow(s, 14.0) * 0.14) * uSunAmt;

    float m = dot(v, normalize(uMoonDir));
    float md = smoothstep(0.99925, 0.99962, m);
    c += vec3(0.94, 0.96, 1.0) * (md * 0.9 + pow(max(m, 0.0), 65.0) * 0.22 + pow(max(m, 0.0), 10.0) * 0.04) * uMoonAmt * (1.0 - cm * 0.75);

    if (v.y < 0.0) {
        c = mix(uHorColor, uGroundColor, min(-v.y * 5.0, 1.0));
    }
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
"""

    const val UNLIT_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec3 aColor;
uniform mat4 uModel;
uniform mat4 uViewProj;
out vec2 vUv;
out vec3 vColor;
void main() {
    vUv = aUv;
    vColor = aColor;
    gl_Position = uViewProj * uModel * vec4(aPos, 1.0);
}
"""

    const val UNLIT_FS = """#version 300 es
precision mediump float;
in vec2 vUv;
in vec3 vColor;
uniform sampler2D uTex;
uniform vec3 uTint;
uniform float uAlpha;
out vec4 fragColor;
void main() {
    vec4 t = texture(uTex, vUv);
    fragColor = vec4(t.rgb * vColor * uTint, t.a * uAlpha);
}
"""
}
