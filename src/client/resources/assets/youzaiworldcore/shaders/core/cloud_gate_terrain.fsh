#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Atlas;
layout(location = 0) in vec3 relative;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) in vec2 texCoord;
layout(location = 3) in float skyLight;
layout(location = 0) out vec4 fragColor;

void main() {
    int layer = int(ColorModulator.w);
    vec4 texel = layer == 1 ? textureLod(Atlas, texCoord, 0.0) : texture(Atlas, texCoord);
    vec4 color = texel * vertexColor;
    if (color.a < (layer == 2 ? 0.001 : 0.5)) discard;
    float fog = smoothstep(40.0, 59.0, length(relative));
    vec3 horizon = TextureMat[1].rgb;
    vec3 fogColor = mix(horizon * 0.08, horizon, smoothstep(0.0, 1.0, skyLight));
    fragColor = vec4(mix(color.rgb, fogColor, fog), layer == 2 ? color.a : 1.0);
}
