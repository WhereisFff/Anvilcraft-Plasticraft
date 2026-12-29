#version 150

uniform vec3 EditorData;
uniform vec4 ColorModulator;
uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    // 顶点光照只调制 RGB，避免透视插值误差将不透明像素分到半透明通道。
    vec4 color = texture(Sampler0, texCoord0) * ColorModulator;
    color.rgb *= vertexColor.rgb;
    bool translucent = EditorData.z < 0.0;
    if (color.a <= 0.0 || (color.a < 1.0) != translucent) {
        discard;
    }
    fragColor = color;
}
