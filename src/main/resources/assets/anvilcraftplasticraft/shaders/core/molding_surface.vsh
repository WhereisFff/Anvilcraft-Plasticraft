#version 150

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 EditorData;

in vec3 Position;
in vec2 UV0;
in vec4 Color;

out vec2 texCoord0;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    bool hovered = gl_VertexID >= EditorData.x && gl_VertexID < EditorData.y;
    vertexColor = hovered ? mix(Color, vec4(1.0), 0.3) : Color;
}
