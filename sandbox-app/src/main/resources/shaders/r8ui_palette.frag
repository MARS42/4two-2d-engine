#version 330 core
in vec2 vUv;
in vec4 vColor;
uniform usampler2D uTexture;
out vec4 FragColor;
void main() {
    ivec2 size = textureSize(uTexture, 0);
    ivec2 texel = clamp(ivec2(vUv * vec2(size)), ivec2(0), size - ivec2(1));
    uint id = texelFetch(uTexture, texel, 0).r;
    vec3 rgb = vec3(0.08, 0.10, 0.14);
    if (id == 1u) rgb = vec3(0.55, 0.40, 0.25);
    else if (id == 2u) rgb = vec3(0.45, 0.48, 0.52);
    else if (id == 3u) rgb = vec3(0.20, 0.72, 0.35);
    FragColor = vec4(rgb, 0.85) * vColor;
}
