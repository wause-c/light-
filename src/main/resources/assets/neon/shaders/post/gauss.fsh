#version 330

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform BlurConfig {
    vec2 BlurDir;
    float Radius;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 step = BlurDir / InSize;
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (float a = -Radius; a <= Radius; a += 2.0) {
        float w = exp(-a * a / (Radius * Radius * 0.35));
        sum += texture(InSampler, texCoord + step * a).rgb * w;
        total += w;
    }
    fragColor = vec4(sum / total, 1.0);
}
