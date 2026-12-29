#version 150

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 EditorData;

in vec3 Position;
in vec2 UV0;
in vec4 Color;

out vec4 vertexColor;

// 仅线段批次使用两个分量保存方向，表面批次的纹理坐标独立。
vec3 decodeDirection(vec2 packedAxis) {
    vec3 axis = vec3(packedAxis, 1.0 - abs(packedAxis.x) - abs(packedAxis.y));
    vec2 signs = vec2(axis.x < 0.0 ? -1.0 : 1.0, axis.y < 0.0 ? -1.0 : 1.0);
    axis.xy -= signs * max(-axis.z, 0.0);
    return axis;
}

void main() {
    int corner = gl_VertexID % 4;
    bool atEnd = corner == 1 || corner == 2;
    int edge = (gl_VertexID / 4) * 2;
    vec3 position = Position;
    vec3 direction = decodeDirection(UV0);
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
    point.xy += offset * vec2(ratio, 1.0) * (EditorData.z * point.w);
    gl_Position = point;
    bool hovered = edge >= EditorData.x && edge < EditorData.y;
    vertexColor = hovered ? mix(Color, vec4(1.0), 0.3) : Color;
}
