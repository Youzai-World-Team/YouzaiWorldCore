#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sun;
uniform sampler2D Moon;
uniform sampler2D Clouds;
layout(location = 0) in vec3 ray;
layout(location = 0) out vec4 fragColor;

vec2 cubeUV(vec3 d) {
    vec3 a = abs(d);
    if (a.x >= max(a.y, a.z)) return d.zy / a.x;
    if (a.y >= a.z) return d.xz / a.y;
    return d.xy / a.z;
}

float stars(vec3 d) {
    vec2 p = cubeUV(d) * 100.0;
    vec3 q = fract(floor(p).xyx * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    float id = fract((q.x + q.y) * q.z);
    return step(0.994, id) * (1.0 - smoothstep(0.06, 0.21, length(fract(p) - 0.5)));
}

vec3 lights(vec3 d, vec2 sun) {
    vec3 rotated = vec3(d.z, dot(d.xy, sun), dot(d.xy, vec2(-sun.y, sun.x)));
    float night = 1.0 - clamp(sun.y * 2.0 + 0.25, 0.0, 1.0);
    vec3 light = vec3(stars(rotated) * night * night * 0.5);
    vec2 p = rotated.xz / max(0.01, abs(rotated.y));
    if (rotated.y > 0.0 && max(abs(p.x), abs(p.y)) < 0.3) {
        vec4 texel = texture(Sun, p / 0.6 + 0.5);
        light += texel.rgb * texel.a;
    }
    if (rotated.y < 0.0 && max(abs(p.x), abs(p.y)) < 0.2) {
        vec4 texel = texture(Moon, vec2(-p.x, p.y) / 0.4 + 0.5);
        light += texel.rgb * texel.a;
    }
    return light;
}

void main() {
    vec3 d = normalize(ray);
    vec3 sky = TextureMat[0].rgb;
    float angle = TextureMat[0].w;
    vec2 sun = vec2(-sin(angle), cos(angle));
    vec3 horizon = TextureMat[1].rgb;
    float clear = 1.0 - TextureMat[1].w;
    vec3 cloud = TextureMat[2].xyz;
    vec3 color = mix(horizon, sky, smoothstep(0.0, 0.30, d.y));
    color += lights(d, sun) * clear * smoothstep(-0.05, 0.04, d.y);
    if (d.y * cloud.y > 0.0) {
        float distanceToClouds = cloud.y / d.y;
        vec2 uv = (cloud.xz + d.xz * distanceToClouds) / 3072.0;
        float cover = texture(Clouds, fract(uv)).a * (1.0 - smoothstep(360.0, 640.0, distanceToClouds));
        color = mix(color, horizon * 1.12, cover * 0.78);
    }
    fragColor = vec4(color, 1.0);
}
