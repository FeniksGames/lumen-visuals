#version 330

// Текст из SDF-атласа. UV1.x — мягкость края (тени), UV1.y — сдвиг порога (жирность), оба в 1/1000.
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;

out vec4 vertexColor;
out vec2 texCoord0;
flat out vec2 params;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexColor = Color;
    texCoord0 = UV0;
    params = vec2(UV1) / 1000.0;
}
