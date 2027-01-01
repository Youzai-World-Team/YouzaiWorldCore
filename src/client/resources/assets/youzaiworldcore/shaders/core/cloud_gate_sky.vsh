#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

layout(location = 0) out vec3 ray;

void main() {
    vec2 corner = vec2(gl_VertexIndex & 1, gl_VertexIndex >> 1) * 2.0 - 1.0;
    gl_Position = vec4(corner, 0.0, 1.0);
    ray = mat3(ModelViewMat) * vec3(corner * vec2(1.5, 2.0), 0.0) - ColorModulator.xyz;
}
