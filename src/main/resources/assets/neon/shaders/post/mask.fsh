#version 330

uniform sampler2D InSampler;
uniform sampler2D OrigSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 OrigSize;
};

layout(std140) uniform MaskConfig {
    float Scale;
};

in vec2 texCoord;
out vec4 fragColor;

// 1 inside a rounded rectangle, 0 outside (GUI pixels)
float panel(vec2 p, vec2 pos, vec2 size, float r) {
    vec2 q = abs(p - pos - size * 0.5) - size * 0.5 + r;
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
    return clamp(0.5 - d * Scale, 0.0, 1.0);
}

void main() {
    vec2 p = vec2(texCoord.x, 1.0 - texCoord.y) * OutSize / Scale;
    // same layout as Menu.java: main panel, preview panel, page strip
    vec2 screen = ceil(OutSize / Scale);
    float side = screen.x >= 448.0 ? 94.0 : 72.0;
    vec2 origin = floor(screen * 0.5) - vec2(floor((354.0 + side) * 0.5), 120.0);
    float m = max(panel(p, origin, vec2(300.0, 240.0), 14.0),
                  panel(p, origin + vec2(303.0, 0.0), vec2(side, 240.0), 14.0));
    m = max(m, panel(p, origin + vec2(306.0 + side, 0.0), vec2(48.0, 87.0), 10.0));
    fragColor = mix(texture(OrigSampler, texCoord), texture(InSampler, texCoord), m);
}
