#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) out vec2 portalUV;

void main() {
    portalUV = vec2(gl_VertexIndex & 1, gl_VertexIndex >> 1);
    gl_Position = ProjMat * ModelViewMat * vec4(portalUV * 2.0 - 1.0, 0.0, 1.0);
}
