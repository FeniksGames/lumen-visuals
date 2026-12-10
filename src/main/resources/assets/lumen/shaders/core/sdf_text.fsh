#version 330

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};

uniform sampler2D Sampler0;

in vec4 vertexColor;
in vec2 texCoord0;
flat in vec2 params;

out vec4 fragColor;

void main() {
    float d = texture(Sampler0, texCoord0).r;
    float edge = 0.5 - params.y;
    // ширина перехода — один экранный пиксель, при любом масштабе
    float w = max(fwidth(d) * 0.5, params.x);
    float alpha = smoothstep(edge - w, edge + w, d);
    vec4 color = vertexColor;
    color.a *= alpha;
    if (color.a <= 0.002) {
        discard;
    }
    fragColor = color * ColorModulator;
}
