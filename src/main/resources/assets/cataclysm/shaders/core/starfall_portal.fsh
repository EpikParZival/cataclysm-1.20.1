#version 150

// The Starfall domain's floor as the End portal (2026-12-08: "for the starfall maybe its better to use the animated
// end portal texture"): its sky and fifteen drifting layers of stars, as vanilla's rendertype_end_portal draws them,
// cut to the domain's circle in steps of a quarter block so its edge is drawn in pixels ("pixelate it, also with the
// floor").

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform float GameTime;
uniform vec2 DomainCenter;
uniform vec2 DomainGrid;
uniform float DomainRadiusSquared;

in vec2 localXZ;
in vec4 texProj0;
out vec4 fragColor;

const vec3[] COLORS = vec3[](
    vec3(0.022087, 0.098399, 0.110818),
    vec3(0.011892, 0.095924, 0.089485),
    vec3(0.027636, 0.101689, 0.100326),
    vec3(0.046564, 0.109883, 0.114838),
    vec3(0.064901, 0.117696, 0.097189),
    vec3(0.063761, 0.086895, 0.123646),
    vec3(0.084817, 0.111994, 0.166380),
    vec3(0.097489, 0.154120, 0.091064),
    vec3(0.106152, 0.131144, 0.195191),
    vec3(0.097721, 0.110188, 0.187229),
    vec3(0.133516, 0.138278, 0.148582),
    vec3(0.070006, 0.243332, 0.235792),
    vec3(0.196766, 0.142899, 0.214696),
    vec3(0.047281, 0.315338, 0.321970),
    vec3(0.204675, 0.390010, 0.302066),
    vec3(0.080955, 0.314821, 0.661491)
);

const mat4 SCALE_TRANSLATE = mat4(
    0.5, 0.0, 0.0, 0.25,
    0.0, 0.5, 0.0, 0.25,
    0.0, 0.0, 1.0, 0.0,
    0.0, 0.0, 0.0, 1.0
);

mat4 portalLayer(float layer) {
    mat4 translate = mat4(
        1.0, 0.0, 0.0, 17.0 / layer,
        0.0, 1.0, 0.0, (2.0 + layer / 1.5) * (GameTime * 1.5),
        0.0, 0.0, 1.0, 0.0,
        0.0, 0.0, 0.0, 1.0
    );
    float angle = radians((layer * layer * 4321.0 + layer * 9.0) * 2.0);
    mat2 rotate = mat2(cos(angle), -sin(angle), sin(angle), cos(angle));
    mat2 scale = mat2((4.5 - layer / 4.0) * 2.0);
    return mat4(scale * rotate) * translate * SCALE_TRANSLATE;
}

void main() {
    // The middle of this quarter-block cell of the world's grid decides whether it is inside.
    vec2 cell = (floor((localXZ + DomainGrid) * 4.0) + 0.5) / 4.0 - DomainGrid - DomainCenter;
    if (dot(cell, cell) > DomainRadiusSquared) discard;
    vec3 color = textureProj(Sampler0, texProj0).rgb * COLORS[0];
    for (int i = 0; i < 15; i++) {
        color += textureProj(Sampler1, texProj0 * portalLayer(float(i + 1))).rgb * COLORS[i];
    }
    fragColor = vec4(color, 1.0);
}
