#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV2;
uniform sampler2D Lightmap;

layout(location = 0) out vec3 relative;
layout(location = 1) out vec4 vertexColor;
layout(location = 2) out vec2 texCoord;
layout(location = 3) out float skyLight;

void main() {
    // 门底中心上方两格为原点。出口平面就是反向深度的近裁剪面。
    relative = Position + ModelOffset;
    gl_Position = ModelViewMat * vec4(relative, 1.0);
    vertexColor = Color * sample_lightmap(Lightmap, UV2);
    skyLight = clamp(float(UV2.y) / 240.0, 0.0, 1.0);
    texCoord = UV0;
}
