#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    // 中心逐像素保留原画面，四角同时叠乘横向和纵向的渐隐。
    float opacity = vertexColor.a * vertexColor.r;
    vec4 color = texture(Sampler0, texCoord0);
    if (opacity < 1.0) {
        vec2 stepUV = 3.0 * (1.0 - opacity) / vec2(textureSize(Sampler0, 0));
        vec2 dx = vec2(stepUV.x, 0.0);
        vec2 dy = vec2(0.0, stepUV.y);
        vec4 sides = texture(Sampler0, texCoord0 + dx) + texture(Sampler0, texCoord0 - dx)
                   + texture(Sampler0, texCoord0 + dy) + texture(Sampler0, texCoord0 - dy);
        vec4 corners = texture(Sampler0, texCoord0 + dx + dy) + texture(Sampler0, texCoord0 - dx - dy)
                     + texture(Sampler0, texCoord0 + dx - dy) + texture(Sampler0, texCoord0 - dx + dy);
        color = (4.0 * color + 2.0 * sides + corners) / 16.0;
    }
    // 透明目标已预乘，颜色和透明度必须一同衰减，避免浅色文字在边缘发亮。
    fragColor = color * opacity;
}
