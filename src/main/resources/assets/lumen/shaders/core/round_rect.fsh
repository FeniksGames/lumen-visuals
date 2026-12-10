#version 330

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};

in vec4 vertexColor;
in vec2 localPos;
flat in vec2 halfSize;
flat in vec4 radii;
flat in vec2 params;

out vec4 fragColor;

float roundBox(vec2 p, vec2 b, vec4 r) {
    // ось Y в GUI смотрит вниз: p.y < 0 — верхняя половина
    float rr = p.x < 0.0 ? (p.y < 0.0 ? r.x : r.w) : (p.y < 0.0 ? r.y : r.z);
    vec2 q = abs(p) - b + rr;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - rr;
}

void main() {
    float feather = params.x;
    float outline = params.y;
    vec2 b = max(halfSize - vec2(feather + 1.0), vec2(0.0));
    vec4 r = min(radii, vec4(min(b.x, b.y)));
    float d = roundBox(localPos, b, r);

    float alpha;
    if (feather > 0.0) {
        // мягкая тень/свечение: плавный спад от контура наружу
        alpha = 1.0 - smoothstep(-feather, feather, d);
        alpha *= alpha;
    } else {
        float aa = max(fwidth(d), 1e-4);
        alpha = clamp(0.5 - d / aa, 0.0, 1.0);
        if (outline > 0.0) {
            alpha *= clamp(0.5 + (d + outline) / aa, 0.0, 1.0);
        }
    }

    vec4 color = vertexColor;
    color.a *= alpha;
    if (color.a <= 0.002) {
        discard;
    }
    fragColor = color * ColorModulator;
}
