#version 330

#moj_import <minecraft:dynamictransforms.glsl>
uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
#ifdef MOLDING_TRANSLUCENT
    const bool translucent = true;
#else
    const bool translucent = false;
#endif
    if (color.a <= 0.0 || (color.a < 1.0) != translucent) {
        discard;
    }
    fragColor = color;
}
