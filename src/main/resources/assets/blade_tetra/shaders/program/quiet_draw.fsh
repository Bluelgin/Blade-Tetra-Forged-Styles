#version 150
uniform sampler2D DiffuseSampler;
uniform float ColorLoss;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    vec4 source = texture(DiffuseSampler, texCoord);
    float luma = dot(source.rgb, vec3(0.2126, 0.7152, 0.0722));
    // Let the periphery lose a little more warmth while keeping the route ahead readable.
    vec2 edge = abs(texCoord * 2.0 - 1.0);
    float rim = smoothstep(0.15, 1.1, dot(edge, edge));
    float strength = ColorLoss * (0.91 + 0.20 * rim);
    vec3 grade = mix(source.rgb, vec3(luma), strength);
    fragColor = vec4(grade * (1.0 - ColorLoss * (0.055 + 0.055 * rim)), source.a);
}
