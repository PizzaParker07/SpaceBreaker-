#version 150

// One pixel of a coarse grid over Distant Horizons' depth texture: red = LOD terrain drawn there (depth not at its
// far value), green = the depth itself (coarse, for diagnostics). Read back as colour, which every driver can do.

uniform sampler2D Sampler0; // Distant Horizons depth
uniform float LodFar;

in vec2 screenUv;

out vec4 fragColor;

void main() {
    float d = texture(Sampler0, screenUv).r;
    fragColor = vec4(abs(d - LodFar) > 1.0e-6 ? 1.0 : 0.0, d, 0.0, 1.0);
}
