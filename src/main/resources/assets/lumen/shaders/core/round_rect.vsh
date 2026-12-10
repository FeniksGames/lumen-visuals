#version 330

// Скруглённый прямоугольник для GUI. Квад рисуется с запасом (тень + 1px под сглаживание),
// UV0 — координата точки относительно центра в GUI-пикселях, поэтому abs(UV0) в любой
// вершине = половина размера квада. Остальное упаковано в целые атрибуты (см. UiPipelines).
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
in ivec2 UV2;

out vec4 vertexColor;
out vec2 localPos;
flat out vec2 halfSize;
flat out vec4 radii;
flat out vec2 params;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexColor = Color;
    localPos = UV0;
    halfSize = abs(UV0);
    int a = UV1.x & 0xFFFF;
    int b = UV1.y & 0xFFFF;
    int c = UV2.x & 0xFFFF;
    // радиусы углов: левый верхний, правый верхний, правый нижний, левый нижний (шаг 0.25)
    radii = vec4(a & 0xFF, (a >> 8) & 0xFF, b & 0xFF, (b >> 8) & 0xFF) / 4.0;
    // размытие (шаг 0.25) и толщина обводки (шаг 1/16)
    params = vec2(float(c & 0xFF) / 4.0, float((c >> 8) & 0xFF) / 16.0);
}
