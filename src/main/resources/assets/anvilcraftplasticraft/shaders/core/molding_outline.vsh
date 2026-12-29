#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 StartPos;
layout(location = 1) in vec3 EndPos;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec4 vertexColor;

void main() {
    int corner = gl_VertexIndex % 4;
    bool atEnd = corner == 1 || corner == 2;
    int edge = gl_InstanceIndex * 2;
    vec3 position = atEnd ? EndPos : StartPos;
    vec3 direction = EndPos - StartPos;
    vec4 point = ProjMat * (ModelViewMat * vec4(position, 1.0));
    vec4 axis = ProjMat * (ModelViewMat * vec4(direction, 0.0));
    // 先求投影直线的方向，避免端点穿过相机平面时除以零或翻转。
    float ratio = abs(ProjMat[0][0] / ProjMat[1][1]);
    vec2 tangent = axis.xy * point.w - point.xy * axis.w;
    tangent.x /= ratio;
    float lengthSquared = dot(tangent, tangent);
    tangent = lengthSquared > 1e-16 ? tangent * inversesqrt(lengthSquared) : vec2(1.0, 0.0);
    vec2 normal = vec2(-tangent.y, tangent.x);
    vec2 offset = (atEnd ? tangent : -tangent) + (corner < 2 ? -normal : normal);
    point.xy += offset * vec2(ratio, 1.0) * (ModelOffset.z * point.w);
    gl_Position = point;
    bool hovered = edge >= ModelOffset.x && edge < ModelOffset.y;
    vertexColor = hovered ? mix(Color, vec4(1.0), 0.3) : Color;
}
