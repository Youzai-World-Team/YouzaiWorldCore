#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Scene;
layout(location = 0) in vec2 portalUV;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 color = texture(Scene, portalUV).rgb;
    float reveal = ColorModulator.a;
    if (reveal < 1.0) {
        float front = mix(-0.08, 1.08, reveal) + 0.05 * sin(6.2831853 * (4.0 * portalUV.x + 0.5 * reveal));
        if (portalUV.y > front) discard;
        color = mix(color, vec3(0.54, 0.96, 1.0), smoothstep(front - 0.035, front, portalUV.y));
    }
    fragColor = vec4(color, 1.0);
}
